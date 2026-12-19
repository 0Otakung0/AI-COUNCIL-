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
- Optional OpenAI-compatible Chat Completions endpoint using HttpURLConnection.
- Settings persisted with SharedPreferences.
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
- Provider-neutral `AIProviderAdapter` contract and the first `OpenAICompatibleAdapter` implementation are now in place; Anthropic and Gemini adapters are not implemented yet.
- Current app still has only two configurable agents sharing one OpenAI-compatible endpoint; it is not yet a multi-provider member system.
- Provider-specific Anthropic and Gemini connectors are not implemented.
- A true end-to-end multi-provider meeting has not been tested.
- Physical Android installation, layout, network, and lifecycle testing remain outstanding.
- Automatic Council resume after an approved AI-proposed tool call is implemented in commits `6e81edf` and `9b8c5c9`; the associated APK workflows must complete successfully before this change is considered build-verified.
- One MCP server is supported at a time.
- Planner JSON extraction and schema validation remain limited.

## Next steps
1. Keep the provider-neutral adapter contract stable and add tested provider-specific adapters (Anthropic Messages and Gemini) without changing the current OpenAI-compatible behavior.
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
- Commit `08a8ffb` adds `AIProviderAdapter` and `OpenAICompatibleAdapter`; commit `5c9bbee` routes the existing model call through this adapter. This is a refactoring foundation only: no new provider is enabled by this change.
- Approved AI-proposed tool calls now resume the Council automatically after a successful tool response (commits `6e81edf`, `9b8c5c9`). Workflow runs #29 and #30 are still being checked.
- API keys are stored in app SharedPreferences in this MVP; secure encrypted credential storage should be implemented before production use. Do not commit keys.
