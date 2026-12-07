import h2.config
import h2.connection

from parsers import http2_parser


def _client_stream() -> bytes:
    config = h2.config.H2Configuration(client_side=True, header_encoding="utf-8")
    connection = h2.connection.H2Connection(config=config)
    connection.initiate_connection()
    connection.send_headers(
        1,
        [
            (":method", "POST"),
            (":path", "/api/v1/ping"),
            (":scheme", "https"),
            (":authority", "example.test"),
        ],
        end_stream=False,
    )
    connection.send_data(1, b'{"a":1}', end_stream=True)
    return connection.data_to_send()


def test_parses_request_stream_headers_and_data():
    events = http2_parser.parse_frames(_client_stream(), client_side=False)
    kinds = [event["type"] for event in events]
    assert "request" in kinds
    assert "data" in kinds
    request = next(event for event in events if event["type"] == "request")
    assert request["headers"][":path"] == "/api/v1/ping"
    assert request["headers"][":method"] == "POST"


def test_correlates_by_stream_id_not_order():
    streams = http2_parser.correlate(http2_parser.parse_frames(_client_stream(), client_side=False))
    assert streams[1]["data_bytes"] == 7
    assert streams[1]["request"][":authority"] == "example.test"
