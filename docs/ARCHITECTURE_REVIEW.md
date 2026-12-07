# ARCHITECTURE_REVIEW

## Current shape

UI (Compose) -> MainViewModel -> repositories -> Room.
Capture: VpnService -> tun read loop -> PacketProcessor -> ConnectionTracker -> Room + StateFlow.

Separation is reasonable: the service owns the tunnel, the tracker owns interpretation, repositories own queries, the VM owns UI state. No business logic sits in Compose.

## Findings

1. Single ViewModel. MainViewModel exposes about 20 flows for seven screens. It works but it is the highest-churn file; splitting per screen would reduce risk in later phases.
2. Tracker does too much. It parses DNS correlation, HTTP metadata, attribution, counters and persistence in one class. The classification layer now sits in its own objects, which is the right direction.
3. Missing abstraction for a second capture source. Root mode and the authorized proxy need a CaptureSource interface so the tracker is not tied to the VpnService loop.
4. No backend boundary. There is no serialisation contract for sessions/connections/DNS, which phase 6 needs before it can accept uploads.
5. No capability model. The UI has no way to express WORKING / PARTIAL / BLOCKED per feature, which the PRD requires.

## Recommended order

CaptureSource interface -> serialisation DTOs -> Python backend -> Gemini -> capability flags in UI. Doing the backend before the DTOs would force a rewrite of the uploader.
