#!/usr/bin/env python3
"""Registers the Avro contracts in the schema registry (Apicurio, Confluent-compatible API).

  scripts/avro-registry.py normalize <file.avsc>
  scripts/avro-registry.py check    [--dir contracts/avro]
  scripts/avro-registry.py register --url http://localhost:8087 [--dir contracts/avro]

check     validates the layout: <dir>/<service>/<service>.<entity>-<event>.v<major>.avsc
register  runs check, then registers each file as a version of the subject <topic>-value.
          Registering the same schema again changes nothing. Exits with 1 if any is rejected.
normalize prints the schema exactly as "register" sends it.

Why normalize: with auto-registration off, the Apicurio serializer looks its schema up by content.
It uses the schema embedded in the generated class, which avro-maven-plugin rewrites (stringType=String
adds "avro.java.string", names are shortened...). The registered text must match it, so this script
applies the same rewrite. SchemaRegistryIT proves it against the real plugin and serializer.

Only the Python standard library is used.
"""
import argparse
import json
import pathlib
import re
import sys
import urllib.error
import urllib.request

PRIMITIVES = {"null", "boolean", "int", "long", "float", "double", "bytes", "string"}
NAMED = {"record", "error", "enum", "fixed"}
# Logical types Avro knows for "string". Those fields become Java types, not String.
STRING_LOGICAL_TYPES = {"uuid"}
RESERVED = {
    "record": {"type", "name", "namespace", "doc", "fields", "aliases"},
    "error": {"type", "name", "namespace", "doc", "fields", "aliases"},
    "enum": {"type", "name", "namespace", "doc", "symbols", "aliases", "default"},
    "fixed": {"type", "name", "namespace", "doc", "size", "aliases"},
    "array": {"type", "items"},
    "map": {"type", "values"},
}
FIELD_RESERVED = {"name", "type", "doc", "default", "order", "aliases"}
TOPIC = re.compile(r"^[a-z][a-z0-9]*(-[a-z0-9]+)*\.[a-z][a-z0-9]*(-[a-z0-9]+)+\.v[1-9][0-9]*$")


class SchemaError(Exception):
    pass


def full_name(name, namespace):
    return name if "." in name or not namespace else f"{namespace}.{name}"


def short_name(name, namespace):
    """Drops the namespace when it is the enclosing one, as Schema.toString() does."""
    space, _, simple = name.rpartition(".")
    return simple if space == (namespace or "") and simple not in PRIMITIVES else name


def normalize(schema, namespace="", known=None):
    known = set() if known is None else known
    if isinstance(schema, list):
        return [normalize(branch, namespace, known) for branch in schema]
    if isinstance(schema, str):
        if schema in PRIMITIVES:
            return {"type": "string", "avro.java.string": "String"} if schema == "string" else schema
        name = full_name(schema, namespace)
        if name not in known:
            raise SchemaError(f"unknown type {schema!r}: every nested type must be defined in the same file")
        return short_name(name, namespace)
    if not isinstance(schema, dict) or "type" not in schema:
        raise SchemaError(f"not an Avro schema: {json.dumps(schema)}")

    kind = schema["type"]
    if not isinstance(kind, str):  # {"type": {"type": ...}}
        if len(schema) > 1:
            raise SchemaError(f"attributes next to a nested type are lost, move them inside it: {json.dumps(schema)}")
        return normalize(kind, namespace, known)
    if kind in PRIMITIVES:
        props = {key: value for key, value in schema.items() if key != "type"}
        if kind == "string" and schema.get("logicalType") not in STRING_LOGICAL_TYPES:
            props["avro.java.string"] = "String"
        return {"type": kind, **props} if props else kind
    if kind not in RESERVED:
        return normalize(kind, namespace, known)

    result = {"type": kind}
    if kind in NAMED:
        name = full_name(schema["name"], schema.get("namespace", namespace))
        space, _, simple = name.rpartition(".")
        if name in known:
            raise SchemaError(f"type {name} is defined twice")
        known.add(name)
        result["name"] = simple
        if space != namespace:
            result["namespace"] = space
        namespace = space
        if schema.get("doc") is not None:
            result["doc"] = schema["doc"]
    if kind in ("record", "error"):
        result["fields"] = [normalize_field(field, namespace, known) for field in schema["fields"]]  # pyright: ignore[reportArgumentType]
    elif kind == "enum":
        result["symbols"] = schema["symbols"]
        if schema.get("default") is not None:
            result["default"] = schema["default"]
    elif kind == "fixed":
        result["size"] = schema["size"]
    elif kind == "array":
        result["items"] = normalize(schema["items"], namespace, known)  # pyright: ignore[reportArgumentType]
    elif kind == "map":
        result["values"] = normalize(schema["values"], namespace, known)  # pyright: ignore[reportArgumentType]
        result["avro.java.string"] = "String"
    if schema.get("aliases"):
        result["aliases"] = [short_name(full_name(alias, namespace), namespace) for alias in schema["aliases"]]  # pyright: ignore[reportArgumentType]
    result.update({key: value for key, value in schema.items() if key not in RESERVED[kind]})
    return result


def normalize_field(field, namespace, known):
    result = {"name": field["name"], "type": normalize(field["type"], namespace, known)}
    if field.get("doc") is not None:
        result["doc"] = field["doc"]
    if "default" in field:
        result["default"] = field["default"]
    if field.get("order", "ascending") != "ascending":
        result["order"] = field["order"]
    if field.get("aliases"):
        result["aliases"] = field["aliases"]
    result.update({key: value for key, value in field.items() if key not in FIELD_RESERVED})
    return result


def load(path):
    try:
        return json.dumps(normalize(json.loads(path.read_text(encoding="utf-8"))), ensure_ascii=False)
    except json.JSONDecodeError as error:
        raise SchemaError(f"invalid JSON (comments are not allowed, use \"doc\"): {error}") from error
    except KeyError as error:
        raise SchemaError(f"missing attribute {error}") from error


def load_all(directory):
    """Returns {topic: schema}. Raises SchemaError listing every invalid file."""
    schemas, errors = {}, []
    for path in sorted(directory.rglob("*.avsc")):
        topic = path.name.removesuffix(".avsc")
        try:
            if not TOPIC.match(topic):
                raise SchemaError("the file name must be <service>.<entity>-<event>.v<major>.avsc (ADR 0009)")
            service = topic.split(".")[0]
            if path.parent != directory / service:
                raise SchemaError(f"must be in {directory / service}/")
            schemas[topic] = load(path)
        except SchemaError as error:
            errors.append(f"{path}: {error}")
    if errors:
        raise SchemaError("\n".join(errors))
    return schemas


def register(url, topic, schema):
    """Returns the schema id, or raises SchemaError with the reason given by the registry."""
    request = urllib.request.Request(
        f"{url.rstrip('/')}/apis/ccompat/v7/subjects/{topic}-value/versions",
        data=json.dumps({"schema": schema, "schemaType": "AVRO"}).encode(),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return json.load(response)["id"]
    except urllib.error.HTTPError as error:
        raise SchemaError(f"HTTP {error.code}: {error.read().decode(errors='replace')}") from error


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("normalize").add_argument("file", type=pathlib.Path)
    for name in ("check", "register"):
        command = commands.add_parser(name)
        command.add_argument("--dir", type=pathlib.Path, default=pathlib.Path("contracts/avro"))
        if name == "register":
            command.add_argument("--url", required=True, help="registry base URL, without /apis")
    args = parser.parse_args()

    if args.command == "normalize":
        print(load(args.file))
        return 0

    if not args.dir.is_dir():
        raise SchemaError(f"directory not found: {args.dir}")
    schemas = load_all(args.dir)
    print(f"{len(schemas)} schema(s) in {args.dir}")
    if args.command == "check":
        return 0
    failed = False
    for topic, schema in schemas.items():
        try:
            print(f"  ok        {topic}-value (id {register(args.url, topic, schema)})")
        except SchemaError as error:
            failed = True
            print(f"  REJECTED  {topic}-value: {error}", file=sys.stderr)
    return 1 if failed else 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (SchemaError, OSError) as error:
        print(error, file=sys.stderr)
        sys.exit(1)
