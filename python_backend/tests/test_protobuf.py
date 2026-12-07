from parsers import protobuf_parser


def test_wire_format_without_schema_reports_numbers_only():
    payload = b"\x08\x96\x01" + b"\x12\x03abc"
    fields = protobuf_parser.describe(payload)
    assert fields[0]["field"] == 1
    assert fields[0]["wire_type"] == "varint"
    assert fields[0]["value"] == 150
    assert fields[1]["field"] == 2
    assert fields[1]["length"] == 3
    assert fields[1]["name"] == "field_2"


def test_schema_supplies_names():
    fields = protobuf_parser.describe(b"\x08\x01", {1: "version"})
    assert fields[0]["name"] == "version"
