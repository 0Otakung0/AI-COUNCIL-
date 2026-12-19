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
- Tool results are retained for the next Council round and inserted into its prompt.
- Local AI Tool Planner can propose a discovered tool; the user must approve before execution.
- Basic required-field and JSON value-type validation for manual and AI-proposed tool arguments.

## Verified
- User successfully connected the public MCP test fixture at https://mcptest.io/fixtures/echo/mcp, discovered tools, and called add with arguments a=2,b=3; server returned structured result sum=5.
- Manual MCP call path is verified against that test server.
- Android debug APK build previously passed on commit c1ac63d3ec009cd2ddcae0f5771aa310f125ce50 (workflow run #20, as recorded in project handoff).

## In progress / not yet verified
- Current app still has only two configurable agents sharing one OpenAI-compatible endpoint; it is not yet a multi-provider member system.
- Provider-specific Anthropic and Gemini connectors are not implemented.
- A true end-to-end multi-provider meeting has not been tested.
- Physical Android installation, layout, network, and lifecycle testing remain outstanding.
- The user must start the next Council round manually after a tool call to pass the result into the agents.
- One MCP server is supported at a time.
- Planner JSON extraction and schema validation remain limited.

## Next steps
1. Preserve the current MVP and extract its HTTP client into a reusable OpenAI-compatible AI Connector.
2. Introduce configurable AI Member profiles (provider, model, role, enabled state, connection status).
3. Add a multi-member meeting orchestrator that dispatches to each enabled connector and collects normalized responses.
4. Add provider-specific connectors only with tested request/response handling and explicit credential/cost disclosure.
5. Keep MCP Plugins as the Plugin Corridor for tools; distinguish tools from AI members in UI and architecture.
6. Test on a physical Android device and validate real multi-member meetings before calling the feature ready.

## Build configuration
- Android Gradle build via .github/workflows/android-apk.yml.
- Debug artifact name: ai-council-debug-apk.
- Debug APK is for testing; it is not a signed production release.
