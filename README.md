# AI COUNCIL — Android Functional MVP

A minimal native Android application for a two-agent discussion loop.

## Included
- Native Android UI (Kotlin Views)
- Configure two agent names and roles
- Demo mode works without API keys or network access
- Optional OpenAI-compatible chat-completions endpoint (e.g. Ollama on a reachable LAN host)
- Agent 2 receives Agent 1's answer as discussion context
- Settings stored locally with Android SharedPreferences
- HTTP errors displayed in the conversation

## Build
Requires JDK 17 and Android SDK platform 35 and build-tools 35.0.0. The app targets Android 14 (API 34) for a predictable edge-to-edge layout on the MVP screen. From this directory:

```bash
gradle assembleDebug
```

APK output:
`app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions
Push this project to any branch in a GitHub repository, or run the workflow manually from the Actions tab. The workflow at `.github/workflows/android-apk.yml` builds a debug APK and uploads it as an artifact named `ai-council-debug-apk`.

## Local AI setup
Set mode to `Local / OpenAI-compatible API`, then enter the full chat completions URL,
model name, and API key only if your server requires one. For a physical phone, use the
computer/server's LAN IP address, not `10.0.2.2`. The model server must be reachable
from the phone over the network.

Demo mode is scripted and is not a real language model.
