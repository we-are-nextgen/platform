"""Compact notation for the NextGen wave 1 contracts (LLD section 23).

Fields:  "name:type, other:type?"   ('?' = optional)
Types:   uuid str text int num bool ts date uri email json map
         enum:A|B|C   [T] (array)   SchemaName (component ref)
"""
import re

PRIMS = {
    "uuid": {"type": "string", "format": "uuid"},
    "str": {"type": "string", "maxLength": 200},
    "text": {"type": "string", "maxLength": 10000},
    "int": {"type": "integer", "format": "int32"},
    "long": {"type": "integer", "format": "int64"},
    "num": {"type": "number"},
    "bool": {"type": "boolean"},
    "ts": {"type": "string", "format": "date-time"},
    "date": {"type": "string", "format": "date"},
    "uri": {"type": "string", "format": "uri"},  # no maxLength: generated as java.net.URI
    "email": {"type": "string", "format": "email"},
    "json": {"type": "object", "additionalProperties": True},
    "map": {"type": "object", "additionalProperties": {"type": "string"},
            "description": "Locale code to text, for example {\"en\": \"React\"}"},
}


def split_fields(spec):
    out, depth, cur = [], 0, ""
    for ch in spec:
        if ch == "[":
            depth += 1
        elif ch == "]":
            depth -= 1
        if ch == "," and depth == 0:
            out.append(cur.strip())
            cur = ""
        else:
            cur += ch
    if cur.strip():
        out.append(cur.strip())
    return out


def type_schema(t, ref_prefix):
    t = t.strip()
    if t.startswith("[") and t.endswith("]"):
        return {"type": "array", "items": type_schema(t[1:-1], ref_prefix)}
    if t.startswith("enum:"):
        return {"type": "string", "enum": t[5:].split("|")}
    if t.startswith("const:"):
        return {"type": "string", "const": t[6:]}
    m = re.fullmatch(r"int\((\d+)\.\.(\d+)\)", t)
    if m:
        return {"type": "integer", "format": "int32", "minimum": int(m.group(1)), "maximum": int(m.group(2))}
    m = re.fullmatch(r"str\((\d+)\)", t)
    if m:
        return {"type": "string", "maxLength": int(m.group(1))}
    m = re.fullmatch(r"str\((\d+)\.\.(\d+)\)", t)
    if m:
        return {"type": "string", "minLength": int(m.group(1)), "maxLength": int(m.group(2))}
    if t in PRIMS:
        return dict(PRIMS[t])
    if re.fullmatch(r"[A-Z][A-Za-z0-9]*", t):
        return {"$ref": ref_prefix + t}
    raise ValueError("unknown type " + t)


def obj(spec, ref_prefix="#/components/schemas/", desc=None, extra=None):
    props, req = {}, []
    for f in split_fields(spec) if spec else []:
        name, t = f.split(":", 1)
        name = name.strip()
        opt = t.endswith("?")
        t = t.rstrip("?")
        ro = name.startswith("^")  # read-only marker
        name = name.lstrip("^")
        s = type_schema(t, ref_prefix)
        # '^' (read-only) is accepted but not emitted: the server generator drops setters for
        # readOnly properties, and requests already use separate Create/Update schemas.
        props[name] = s
        if not opt:
            req.append(name)
    o = {"type": "object", "properties": props}
    if req:
        o["required"] = req
    o["additionalProperties"] = False
    if desc:
        o["description"] = desc
    if extra:
        o.update(extra)
    return o


def kebab(name):
    return re.sub(r"(?<!^)(?=[A-Z])", "-", name).lower()


def snake(name):
    return re.sub(r"(?<!^)(?=[A-Z])", "_", name).lower()
