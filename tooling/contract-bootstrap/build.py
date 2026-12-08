"""Bootstrap the wave 1 contract files from services.py (LLD section 23).

Usage: python3 build.py <output root>     (writes <root>/platform/...)
"""
import copy
import os
import re
import sys

import yaml

from dsl import obj, type_schema, split_fields, kebab, snake
from services import SERVICES, FOREIGN_EVENTS, SHARED_ERRORS

API_VERSION = "1.0.0"
ERROR_TYPE_BASE = "https://errors.example.org/"   # LLD 23.8: replace when the platform's domain is chosen
GATEWAY_URL = "https://api.example.org"
OIDC_URL = "https://auth.example.org/realms/platform/.well-known/openid-configuration"
BROKER_HOST = "rabbitmq.example.org:5671"

CONTEXT_PREFIX = {"project": "project", "contribution": "contribution", "skill": "skill",
                  "repo": "repository", "reward": "reward"}

SHARED_STATUS = {c: s for c, s, _ in SHARED_ERRORS}

# ------------------------------------------------------------------------------------------
# YAML output: keep key order, block style, no aliases
# ------------------------------------------------------------------------------------------
class Dumper(yaml.SafeDumper):
    def ignore_aliases(self, data):
        return True


def _str_rep(dumper, data):
    if "\n" in data:
        return dumper.represent_scalar("tag:yaml.org,2002:str", data, style="|")
    return dumper.represent_scalar("tag:yaml.org,2002:str", data)


Dumper.add_representer(str, _str_rep)


def dump(path, data, header):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(header)
        yaml.dump(data, f, Dumper=Dumper, sort_keys=False, width=110, allow_unicode=True)


def header(kind, svc):
    return (f"# {kind} for {svc}\n"
            "# Source: LLD section 23 (wave 1 service specifications). Contract first: change this file,\n"
            "# run the generators, then implement. Breaking changes need architect approval (LLD 2, 22).\n")


# ------------------------------------------------------------------------------------------
# Events: names, routing keys, ownership
# ------------------------------------------------------------------------------------------
def routing_key(ctx, event):
    k = kebab(event)
    pre = CONTEXT_PREFIX.get(ctx)
    if pre and k.startswith(pre + "-"):
        k = k[len(pre) + 1:]
    return f"platform.{ctx}.{k}.v1"


EVENT_OWNER = {}      # event -> (context, service name, fields, extra schemas)
for s in SERVICES:
    for e, f in s["publishes"].items():
        EVENT_OWNER[e] = (s["context"], s["name"], f, s.get("event_schemas", {}))
for ctx, d in FOREIGN_EVENTS.items():
    for e, f in d["events"].items():
        EVENT_OWNER[e] = (ctx, d["service"], f, {})


def schema_from_spec(spec, prefix="#/components/schemas/"):
    if spec == "":
        return {"type": "object", "additionalProperties": True,
                "description": "GitHub webhook body, passed through as received"}
    if spec.startswith("enum:"):
        return type_schema(spec, prefix)
    return obj(spec, prefix)


# ------------------------------------------------------------------------------------------
# OpenAPI
# ------------------------------------------------------------------------------------------
def problem_schemas():
    return {
        "Problem": {
            "type": "object",
            "description": "RFC 9457 problem details (LLD 9, 23.8)",
            "required": ["type", "title", "status", "code", "traceId"],
            "properties": {
                "type": {"type": "string", "format": "uri", "examples": [ERROR_TYPE_BASE + "PROJECT_NOT_FOUND"]},
                "title": {"type": "string", "description": "Short message in the caller's language"},
                "status": {"type": "integer", "format": "int32"},
                "detail": {"type": "string"},
                "instance": {"type": "string", "format": "uri-reference"},
                "code": {"type": "string", "pattern": "^[A-Z][A-Z0-9_]*$",
                         "description": "Error code from this service's errors.yaml or the shared catalogue"},
                "traceId": {"type": "string"},
                "errors": {"type": "array", "items": {"$ref": "#/components/schemas/FieldError"}},
            },
        },
        "FieldError": {
            "type": "object", "required": ["field", "code", "message"], "additionalProperties": False,
            "properties": {"field": {"type": "string", "description": "JSON pointer or parameter name"},
                           "code": {"type": "string"}, "message": {"type": "string"}},
        },
    }


def common_components():
    return {
        "securitySchemes": {
            "keycloak": {"type": "openIdConnect", "openIdConnectUrl": OIDC_URL,
                         "description": "Keycloak access token (authorization code with PKCE for people, "
                                        "client credentials for services). Roles and step-up level (acr) "
                                        "are in the token; see x-protection on each operation."},
        },
        "parameters": {
            "Cursor": {"name": "cursor", "in": "query", "required": False,
                       "description": "Opaque cursor from nextCursor of the previous page",
                       "schema": {"type": "string", "maxLength": 500}},
            "Limit": {"name": "limit", "in": "query", "required": False,
                      "schema": {"type": "integer", "format": "int32", "minimum": 1, "maximum": 100, "default": 20}},
            "IfMatch": {"name": "If-Match", "in": "header", "required": True,
                        "description": "ETag from the last read; 412 if the resource changed, 428 if missing",
                        "schema": {"type": "string"}},
            "IdempotencyKey": {"name": "Idempotency-Key", "in": "header", "required": True,
                               "description": "Client-generated UUID; repeats within 24 hours return the first result",
                               "schema": {"type": "string", "format": "uuid"}},
            "AcceptLanguage": {"name": "Accept-Language", "in": "header", "required": False,
                               "description": "Language for messages and translated names (English only at launch, D38)",
                               "schema": {"type": "string", "default": "en"}},
        },
        "headers": {
            "ETag": {"description": "Version of the resource; send it back as If-Match",
                     "schema": {"type": "string"}},
            "Location": {"description": "URL of the created resource", "schema": {"type": "string", "format": "uri-reference"}},
            "RetryAfter": {"description": "Seconds to wait before retrying",
                           "schema": {"type": "integer", "format": "int32"}},
            "CacheControlNoStore": {"description": "Always no-store", "schema": {"type": "string", "const": "no-store"}},
        },
        "schemas": problem_schemas(),
    }


def parse_prot(prot):
    self_check = prot.endswith("+self")
    p = prot.replace("+self", "")
    if ":" in p:
        level, roles = p.split(":", 1)
        level = {"org": "org-role", "project": "project-role", "staff": "staff"}[level]
        roles = roles.split("|")
    else:
        level, roles = p, []
    return level, roles, self_check


def op_errors(svc_errors, o, path_params, level):
    """Map every error the operation can return to its status. Returns {status: [codes]}."""
    codes = list(o.get("err", []))
    if o.get("req") or o.get("query") or path_params:
        codes.append("VALIDATION_FAILED")
    if level not in ("public", "webhook"):
        codes.append("UNAUTHENTICATED")
    if o.get("stepup"):
        codes.append("STEP_UP_REQUIRED")
    if level in ("contributor", "org-role", "project-role", "staff", "service") or o["prot"].endswith("+self"):
        codes.append("FORBIDDEN")
    if o.get("ifmatch"):
        codes += ["PRECONDITION_FAILED", "PRECONDITION_REQUIRED"]
    if level != "service":
        codes.append("RATE_LIMITED")
    codes.append("INTERNAL_ERROR")
    by_status = {}
    for c in codes:
        st = svc_errors.get(c, SHARED_STATUS.get(c))
        if st is None:
            raise KeyError(f"{o['id']}: unknown error code {c}")
        by_status.setdefault(st, [])
        if c not in by_status[st]:
            by_status[st].append(c)
    return dict(sorted(by_status.items()))


STATUS_TEXT = {400: "Bad request", 401: "Unauthenticated or step-up required", 403: "Forbidden",
               404: "Not found", 409: "Conflict with the current state", 412: "Precondition failed",
               422: "Unprocessable request", 428: "Precondition required", 429: "Too many requests",
               500: "Internal error", 503: "Service unavailable"}

PARAM_TYPES = {"externalAccountId": {"type": "integer", "format": "int64"}}


def build_openapi(s):
    comps = common_components()
    svc_errors = {c: st for c, st, _ in s["errors"]}
    for name, spec in s["schemas"].items():
        comps["schemas"][name] = schema_from_spec(spec)
    paths, page_types = {}, set()

    for o in s["ops"]:
        level, roles, self_check = parse_prot(o["prot"])
        path_params = re.findall(r"{(\w+)}", o["path"])
        params = [{"name": p, "in": "path", "required": True,
                   "schema": PARAM_TYPES.get(p, {"type": "string", "format": "uuid"})} for p in path_params]
        if o.get("query"):
            for f in split_fields(o["query"]):
                n, t = f.split(":", 1)
                sch = type_schema(t.rstrip("?"), "#/components/schemas/")
                prm = {"name": n.strip(), "in": "query", "required": not t.endswith("?"), "schema": sch}
                if sch.get("type") == "array":
                    prm.update(style="form", explode=True)
                params.append(prm)
        if o.get("page"):
            params += [{"$ref": "#/components/parameters/Cursor"}, {"$ref": "#/components/parameters/Limit"}]
        if o.get("ifmatch"):
            params.append({"$ref": "#/components/parameters/IfMatch"})
        if o.get("idem"):
            params.append({"$ref": "#/components/parameters/IdempotencyKey"})
        for h in o.get("headers", []):
            params.append({"name": h, "in": "header", "required": True, "schema": {"type": "string"}})
        if level != "service" and level != "webhook":
            params.append({"$ref": "#/components/parameters/AcceptLanguage"})

        oper = {"tags": [o["tag"]], "operationId": o["id"]}
        if o.get("summary"):
            oper["summary"] = o["summary"]
        prot = {"level": level}
        if roles:
            prot["roles"] = roles
        if self_check:
            prot["ownership"] = True
        if o.get("stepup"):
            prot["stepUp"] = True
        oper["x-protection"] = prot
        if level == "public":
            oper["security"] = [{}, {"keycloak": []}]
        elif level == "webhook":
            oper["security"] = []
        elif level == "service":
            oper["security"] = [{"keycloak": []}]  # client credentials; level in x-protection
        else:
            oper["security"] = [{"keycloak": []}]
        if params:
            oper["parameters"] = params

        if o.get("req"):
            content = {"application/json": {"schema": {"$ref": f"#/components/schemas/{o['req']}"}}}
            if o.get("csv"):
                content["text/csv"] = {"schema": {"type": "string",
                                                  "description": "Header row value,expiresAt,valueHint"}}
            oper["requestBody"] = {"required": True, "content": content}

        responses = {}
        resp, status = o["resp"], o.get("status")
        if resp is None:
            responses["204"] = {"description": "Done"}
        elif resp == "Accepted":
            responses["202"] = {"description": "Accepted for processing"}
        else:
            ref = resp
            if o.get("page"):
                ref = resp + "Page"
                page_types.add(resp)
            r = {"description": "Created" if status == 201 else "OK",
                 "content": {"application/json": {"schema": {"$ref": f"#/components/schemas/{ref}"}}}}
            hdrs = {}
            if o.get("etag") or o.get("ifmatch"):
                hdrs["ETag"] = {"$ref": "#/components/headers/ETag"}
            if status == 201:
                hdrs["Location"] = {"$ref": "#/components/headers/Location"}
            if o.get("nostore"):
                hdrs["Cache-Control"] = {"$ref": "#/components/headers/CacheControlNoStore"}
            if hdrs:
                r["headers"] = hdrs
            responses[str(status or 200)] = r

        for st, codes in op_errors(svc_errors, o, path_params, level).items():
            er = {"description": f"{STATUS_TEXT[st]}. Codes: {', '.join(codes)}",
                  "x-error-codes": codes,
                  "content": {"application/problem+json": {"schema": {"$ref": "#/components/schemas/Problem"}}}}
            if st in (429, 503):
                er["headers"] = {"Retry-After": {"$ref": "#/components/headers/RetryAfter"}}
            responses[str(st)] = er
        oper["responses"] = responses
        paths.setdefault(o["path"], {})[o["method"]] = oper

    for t in sorted(page_types):
        comps["schemas"][t + "Page"] = {
            "type": "object", "required": ["items"], "additionalProperties": False,
            "properties": {"items": {"type": "array", "items": {"$ref": f"#/components/schemas/{t}"}},
                           "nextCursor": {"type": ["string", "null"],
                                          "description": "Absent or null on the last page"}}}

    # order paths: public API, then internal, then webhooks
    def path_key(p):
        return (0 if p.startswith("/api/") else 1 if p.startswith("/internal/") else 2, p)

    doc = {
        "openapi": "3.1.0",
        "info": {"title": f"{s['title']} API", "version": API_VERSION, "description": s["description"],
                 "x-service": s["name"], "x-lld": "Section 23"},
        "servers": [{"url": GATEWAY_URL, "description": "Gateway; placeholder until the platform's domain is chosen"}],
        "tags": [{"name": t} for t in s["tags"]],
        "paths": {p: paths[p] for p in sorted(paths, key=path_key)},
        "components": comps,
    }
    prune(doc)
    return doc


def prune(doc):
    """Drop shared components this service does not reference."""
    import json
    while True:
        text = json.dumps({k: v for k, v in doc.items()})
        removed = False
        for kind in ("parameters", "headers", "schemas"):
            for name in list(doc["components"].get(kind, {})):
                if f'"#/components/{kind}/{name}"' not in text:
                    del doc["components"][kind][name]
                    removed = True
        if not removed:
            break


# ------------------------------------------------------------------------------------------
# AsyncAPI
# ------------------------------------------------------------------------------------------
def envelope_schema():
    return {
        "type": "object",
        "description": "CloudEvents 1.0 structured envelope (LLD 6). The outbox relay fills these fields.",
        "required": ["specversion", "id", "source", "type", "time", "datacontenttype", "data"],
        "properties": {
            "specversion": {"type": "string", "const": "1.0"},
            "id": {"type": "string", "format": "uuid", "description": "Unique per event; consumers deduplicate on it (inbox)"},
            "source": {"type": "string", "description": "/platform/<service>, for example /platform/contribution-service"},
            "type": {"type": "string", "description": "Same as the routing key"},
            "subject": {"type": "string", "description": "ID of the aggregate the event is about"},
            "time": {"type": "string", "format": "date-time"},
            "datacontenttype": {"type": "string", "const": "application/json"},
            "traceparent": {"type": "string", "description": "W3C trace context"},
            "data": {"type": "object"},
        },
    }


def build_asyncapi(s):
    ctx = s["context"]
    channels, operations, messages = {}, {}, {}
    schemas = {"CloudEventEnvelope": envelope_schema()}

    def add_event_schemas(event):
        octx, osvc, fields, extras = EVENT_OWNER[event]
        for n, spec in extras.items():
            schemas[n] = obj(spec)
        schemas[event + "Data"] = obj(fields)
        rk = routing_key(octx, event)
        schemas[event + "Event"] = {
            "allOf": [{"$ref": "#/components/schemas/CloudEventEnvelope"},
                      {"type": "object",
                       "properties": {"type": {"const": rk},
                                      "source": {"const": f"/platform/{osvc}"},
                                      "data": {"$ref": f"#/components/schemas/{event}Data"}}}]}
        messages[event] = {
            "name": event, "title": event, "contentType": "application/cloudevents+json",
            "payload": {"$ref": f"#/components/schemas/{event}Event"},
            "x-event-type": rk, "x-owner": osvc,
        }
        return octx, osvc, rk

    for event in s["publishes"]:
        octx, osvc, rk = add_event_schemas(event)
        ch = event[0].lower() + event[1:]
        channels[ch] = {
            "address": rk,
            "messages": {event: {"$ref": f"#/components/messages/{event}"}},
            "bindings": {"amqp": {"is": "routingKey", "bindingVersion": "0.3.0",
                                  "exchange": {"name": f"platform.{ctx}", "type": "topic", "durable": True,
                                               "autoDelete": False, "vhost": "/"}}},
        }
        operations["publish" + event] = {
            "action": "send", "channel": {"$ref": f"#/channels/{ch}"},
            "summary": f"Published through the outbox on exchange platform.{ctx}",
            "messages": [{"$ref": f"#/channels/{ch}/messages/{event}"}],
        }

    for event in s["consumes"]:
        if event not in EVENT_OWNER:
            raise KeyError(f"{s['name']} consumes unknown event {event}")
        octx, osvc, rk = add_event_schemas(event)
        ch = "consume" + event
        queue = f"{ctx}.{octx}"
        channels[ch] = {
            "address": rk,
            "messages": {event: {"$ref": f"#/components/messages/{event}"}},
            "bindings": {"amqp": {"is": "queue", "bindingVersion": "0.3.0",
                                  "queue": {"name": queue, "durable": True, "exclusive": False,
                                            "autoDelete": False, "vhost": "/"}}},
            "x-source-exchange": f"platform.{octx}",
            "x-retry-queues": [f"{queue}.retry.10s", f"{queue}.retry.1m", f"{queue}.retry.10m"],
            "x-dead-letter-queue": f"{queue}.dlq",
        }
        operations["on" + event] = {
            "action": "receive", "channel": {"$ref": f"#/channels/{ch}"},
            "summary": f"Consumed from {osvc} (quorum queue {queue}, idempotent through the inbox)",
            "messages": [{"$ref": f"#/channels/{ch}/messages/{event}"}],
        }

    return {
        "asyncapi": "3.0.0",
        "info": {"title": f"{s['title']} events", "version": API_VERSION,
                 "description": f"Events published and consumed by {s['name']} (LLD 6 and 23). "
                                "Every message is a CloudEvents 1.0 structured envelope; the routing key equals "
                                "the event type."},
        "defaultContentType": "application/cloudevents+json",
        "servers": {"broker": {"host": BROKER_HOST, "protocol": "amqps",
                               "description": "RabbitMQ (D1); host is a placeholder"}},
        "channels": channels,
        "operations": operations,
        "components": {"messages": messages, "schemas": schemas},
    }


# ------------------------------------------------------------------------------------------
# errors.yaml
# ------------------------------------------------------------------------------------------
def build_errors(name, bundle, errors, note):
    return {
        "service": name,
        "typeBase": ERROR_TYPE_BASE,
        "messageBundle": bundle,
        "note": note,
        "codes": [{"code": c, "status": st, "title": t, "messageKey": f"{bundle}.{c.lower()}"}
                  for c, st, t in errors],
    }


def main(root):
    base = os.path.join(root, "platform")
    common = os.path.join(base, "contracts", "common")
    dump(os.path.join(common, "errors.yaml"),
         build_errors("common", "errors.common", SHARED_ERRORS,
                      "Shared codes every service may return (LLD 23.8). Service files add their own."),
         "# Shared error catalogue (LLD 9 and 23.8)\n")
    comp = common_components()
    dump(os.path.join(common, "openapi-common.yaml"),
         {"openapi": "3.1.0", "info": {"title": "Shared components", "version": API_VERSION},
          "paths": {}, "components": comp},
         "# Shared OpenAPI components. Each service's openapi.yaml carries a copy so it is self-contained\n"
         "# for the generators; change both together (the contract check compares them).\n")
    dump(os.path.join(common, "cloudevents-envelope.yaml"), envelope_schema(),
         "# CloudEvents 1.0 envelope used by every asyncapi.yaml (LLD 6)\n")

    for s in SERVICES:
        d = os.path.join(base, "services", s["name"], "contracts")
        dump(os.path.join(d, "openapi.yaml"), build_openapi(s), header("OpenAPI 3.1", s["name"]))
        dump(os.path.join(d, "asyncapi.yaml"), build_asyncapi(s), header("AsyncAPI 3.0", s["name"]))
        dump(os.path.join(d, "errors.yaml"),
             build_errors(s["name"], f"errors.{s['context']}", s["errors"],
                          "Service codes; shared codes are in platform/contracts/common/errors.yaml"),
             header("Error codes", s["name"]))
    print("written to", base)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "out")
