"""Protobuf wire format. Without a schema only field numbers and wire types are known,
so no field names are invented."""

from __future__ import annotations

WIRE_TYPES = {0: "varint", 1: "fixed64", 2: "length_delimited", 5: "fixed32"}


def _read_varint(data: bytes, index: int) -> tuple[int, int]:
    result = 0
    shift = 0
    while index < len(data):
        byte = data[index]
        index += 1
        result |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return result, index
        shift += 7
        if shift > 63:
            raise ValueError("varint too long")
    raise ValueError("truncated varint")


def decode_wire(data: bytes) -> list[dict]:
    fields: list[dict] = []
    index = 0
    while index < len(data):
        key, index = _read_varint(data, index)
        field_number, wire_type = key >> 3, key & 0x07
        entry = {"field": field_number, "wire_type": WIRE_TYPES.get(wire_type, str(wire_type))}
        if wire_type == 0:
            value, index = _read_varint(data, index)
            entry["value"] = value
        elif wire_type == 1:
            entry["value"] = data[index : index + 8].hex()
            index += 8
        elif wire_type == 2:
            length, index = _read_varint(data, index)
            chunk = data[index : index + length]
            index += length
            entry["length"] = length
            entry["hex"] = chunk[:32].hex()
        elif wire_type == 5:
            entry["value"] = data[index : index + 4].hex()
            index += 4
        else:
            fields.append(entry)
            break
        fields.append(entry)
    return fields


def describe(data: bytes, schema: dict[int, str] | None = None) -> list[dict]:
    fields = decode_wire(data)
    for entry in fields:
        entry["name"] = (schema or {}).get(entry["field"], f"field_{entry['field']}")
    return fields
