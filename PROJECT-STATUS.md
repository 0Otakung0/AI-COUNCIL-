# AI COUNCIL — Project status

## Product direction
AI COUNCIL is a central meeting room for multiple external AI members. AI providers are departments/members; Plugins are the corridor for tools and external integrations. See [docs/AI-CONNECTOR-ARCHITECTURE.md](docs/AI-CONNECTOR-ARCHITECTURE.md).

Important distinction:
- AI Connectors let models participate and return responses.
- MCP Plugins expose tools/capabilities; MCP by itself does not make ChatGPT, Claude, Gemini, or Grok a meeting participant.
- Consumer app login sessions cannot be treated as provider API credentials. Each external AI requires an officially supported API, authorized connector, or documented user-operated bridge.
- Free access is provider-dependent; do not promise every provider is free or bypass API authentication/billing.

## Target
Functional Android APK MVP, evolving toward a multi-provider Council. Preserve the existing working two-agent and MCP functionality while adding real AI member connectors.

## Implemented
- Native Kotlin Android UI (programmatic Views; no Compose).
- Two configurable agents and a shared one-round discussion flow.
- Demo mode with scripted responses (not a real language model).
- Provider adapter layer with OpenAI-compatible Chat Completions, native Anthropic Messages, and native Google Gemini generateContent request/response handling using HttpURLConnection.
- Separate provider selection, model ID, and credentials for each of the two built-in Council member seats; member 2 can inherit member 1 settings when using the same provider.
- Non-secret settings persisted with SharedPreferences; provider API keys are encrypted with Android Keystore (AES-GCM), with one-time migration from legacy plaintext preferences.
- MCP Streamable HTTP connection, initialization, protocol/session headers, tool discovery, and tool calls.
- MCP tool catalog and manual JSON arguments dialog.
- User approval is required before every tool call.
- Tool results are retained and inserted into the next Council round's prompt.
- When an AI-proposed MCP tool is explicitly approved and succeeds, the app automatically resumes the Council round with the tool result; manually invoked tools do not auto-start a meeting.
- Local AI Tool Planner can propose a discovered tool; the user must approve before execution.
- Basic required-field and JSON value-type validation for manual and AI-proposed tool arguments.

## Verified
- User successfully connected the public MCP test fixture at https://mcptest.io/fixtures/echo/mcp, discovered tools, and called add with arguments a=2,b=3; server returned structured result sum=5.
- Manual MCP call path is verified against that test server.
- Android debug APK build previously passed on commit c1ac63d3ec009cd2ddcae0f5771aa310f125ce50 (workflow run #20, as recorded in project handoff).

## In progress / not yet verified
- Native Anthropic Messages and Google Gemini `generateContent` adapters and the OpenAI-compatible adapter are implemented. Request/response fixture tests have been added; CI is being updated to execute them before packaging.
- Current app still has two built-in member seats; it can now select OpenAI-compatible, Anthropic, or Gemini connectors per seat, but dynamic member management and larger councils are not implemented.
- Live Anthropic/Gemini requests have not been tested with real credentials; adapter fixture tests do not prove live provider access.
- A true end-to-end multi-provider meeting has not been tested; live provider tests require the user's own provider credentials and may consume provider quota or incur charges.
- Physical Android installation, layout, network, and lifecycle testing remain outstanding.
- Automatic Council resume after an approved AI-proposed tool call is implemented in commits `6e81edf` and `9b8c5c9`; workflows #29 and #30 passed.
- One MCP server is supported at a time.
- Planner JSON extraction and schema validation remain limited.

## Next steps
1. Run provider adapter unit tests in CI, confirm the combined debug APK build, then perform opt-in live connection tests with provider credentials; never expose keys in logs or source.
2. Introduce configurable AI Member profiles (provider, model, role, enabled state, connection status).
3. Add a multi-member meeting orchestrator that dispatches to each enabled connector and collects normalized responses.
4. Add provider-specific connectors only with tested request/response handling and explicit credential/cost disclosure.
5. Keep MCP Plugins as the Plugin Corridor for tools; distinguish tools from AI members in UI and architecture.
6. Test on a physical Android device and validate real multi-member meetings before calling the feature ready.

## Build configuration
- Android Gradle build via .github/workflows/android-apk.yml.
- Debug artifact name: ai-council-debug-apk.
- Debug APK is for testing; it is not a signed production release.

## Latest connector implementation
- Commit `4bba619424b09a1561a8a74c8b3545e5b9a5e9c7` adds per-member connection-test actions. Workflow run #27 (`50468259796`) completed successfully and uploaded the debug APK artifact.
- Settings now allow a separate OpenAI-compatible Chat Completions URL, model ID, and API key for Council member 1 and member 2.
- Member 2 falls back to member 1's connector values when its own endpoint/model/key are left blank, preserving the simple single-endpoint setup.
- The app labels this mode as External AI connectors rather than Local AI.
- This is an initial multi-endpoint foundation, not yet a full multi-provider implementation: both members currently use the same OpenAI-compatible request/response format.
- Native Anthropic Messages and Google Gemini connectors, dynamic member management beyond the two built-in seats, and full round-robin multi-member orchestration remain future work.
- Settings include separate 'save and test connection' actions for member 1 and member 2. The test sends a minimal Chat Completions request and displays either the model response or the HTTP/network error. CI build #27 passed; physical-device testing remains outstanding.
- Commits `08a8ffb` and `5c9bbee` add the provider-neutral adapter contract and route the existing OpenAI-compatible call through it.
- Commits `55fa3d4`, `595f5b7`, `36c1bed`, `a676ffb`, `0c7c13e`, and `55ce180` add native Anthropic/Gemini adapters, provider selection per member, request/response normalization, and provider-specific credential/endpoint validation. The Anthropic payload omits sampling fields removed in API version `2026-10-21`; Gemini model IDs are validated before URL construction.
- Commits `12cc7af` and `71a6876` add JVM fixture tests for all three adapters. CI workflow now runs `testDebugUnitTest` before `assembleDebug` (commit pending verification).
- Approved AI-proposed tool calls now resume the Council automatically after a successful tool response (commits `6e81edf`, `9b8c5c9`). Workflow runs #29 and #30 passed.
- Provider API keys are encrypted with Android Keystore AES-GCM in commit `b7368f7`; workflow verification is pending. This is safer local storage, but the app still sends keys to the selected provider over HTTPS. Never commit keys or paste them into chat. Production review and device testing remain required.
