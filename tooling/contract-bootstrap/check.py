"""Cross-checks from LLD 9 and 23: error codes and event wiring across the contract files."""
import glob, os, sys, yaml
root = sys.argv[1]
fail = 0
schemas = {}  # (event, service) -> data schema with its references resolved; x-owner names the source
def resolve(node, all_schemas):
    if isinstance(node, dict):
        if "$ref" in node:
            return resolve(all_schemas[node["$ref"].split("/")[-1]], all_schemas)
        return {k: resolve(v, all_schemas) for k, v in node.items()}
    return [resolve(v, all_schemas) for v in node] if isinstance(node, list) else node
shared = {c["code"] for c in yaml.safe_load(open(f"{root}/contracts/common/errors.yaml"))["codes"]}
published = {}
for d in sorted(glob.glob(f"{root}/services/*/contracts")):
    svc = d.split("/")[-2]
    oa = yaml.safe_load(open(f"{d}/openapi.yaml"))
    er = yaml.safe_load(open(f"{d}/errors.yaml"))
    aa = yaml.safe_load(open(f"{d}/asyncapi.yaml"))
    own = {c["code"]: c["status"] for c in er["codes"]}
    used = {}
    for p, ops in oa["paths"].items():
        for m, o in ops.items():
            for st, r in o["responses"].items():
                for c in r.get("x-error-codes", []):
                    used[c] = int(st)
    unused = set(own) - set(used)
    unknown = set(used) - set(own) - shared
    wrong = {c for c in own if c in used and used[c] != own[c]}
    dup = set(own) & shared
    for label, s in [("in errors.yaml but never returned", unused), ("returned but not in any errors.yaml", unknown),
                     ("status differs from errors.yaml", wrong), ("duplicates a shared code", dup)]:
        if s:
            fail = 1; print(f"FAIL {svc}: {label}: {sorted(s)}")
    # Tags group operations into generated interfaces; Quarkus REST matches the most specific class path first,
    # so no tag's common path may cover another tag's routes (tags follow the top-level resource).
    groups = {}
    for p, ops in oa["paths"].items():
        for m, o in ops.items():
            groups.setdefault(o["tags"][0], set()).add(p)
    def common(paths):
        out = []
        for col in zip(*[q.strip("/").split("/") for q in paths]):
            if len(set(col)) != 1:
                break
            out.append(col[0])
        return "/" + "/".join(out)
    bases = {t: common(ps) for t, ps in groups.items()}
    for t, base in bases.items():
        for t2, ps in groups.items():
            for q in ps:
                if t2 != t and (q + "/").startswith(base + "/") and len(base) > len(bases[t2]):
                    fail = 1; print(f"FAIL {svc}: tag '{t}' (path {base}) would catch {q} of tag '{t2}'")
    nops = sum(len(v) for v in oa["paths"].values())
    pubs = [c["address"] for c in aa["channels"].values() if c["bindings"]["amqp"]["is"] == "routingKey"]
    subs = [c["address"] for c in aa["channels"].values() if c["bindings"]["amqp"]["is"] == "queue"]
    for a in pubs: published[a] = svc
    all_schemas = aa["components"]["schemas"]
    for name, m in aa["components"]["messages"].items():
        schemas[(name, svc)] = (m["x-owner"], resolve(all_schemas[name + "Data"], all_schemas))
    print(f"ok   {svc}: {nops} operations, {len(own)} service error codes, publishes {len(pubs)}, consumes {len(subs)}")
    globals().setdefault("SUBS", []).extend((svc, a) for a in subs)
foreign = ("platform.trust-safety.", "platform.achievement.", "platform.lab.")
for svc, a in SUBS:
    if a not in published and not a.startswith(foreign):
        fail = 1; print(f"FAIL {svc} consumes {a}, which no wave 1 contract publishes")
# Consumers carry a copy of each event's schema. It must equal the publisher's, or, while the publisher has no
# contract, the other consumers' copies.
for name in sorted({n for n, _ in schemas}):
    copies = {svc: v for (n, svc), v in schemas.items() if n == name}
    owner = next(iter(copies.values()))[0]
    source = owner if owner in copies else sorted(copies)[0]
    for svc, (_, data) in sorted(copies.items()):
        if data != copies[source][1]:
            fail = 1; print(f"FAIL {svc}: copy of {name}Data differs from {source}'s")
ext = sorted({a for _, a in SUBS if a.startswith(foreign)})
print("events from services without contracts yet:", len(ext)); [print("   ", a) for a in ext]
sys.exit(fail)
