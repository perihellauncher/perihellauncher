# Sorting the drawer with AI

*Nederlands: [ai-sorting.nl.md](ai-sorting.nl.md)*

The full edition of Perihel can ask an AI service to group your apps into drawer tabs. It is optional and off until you set it up. The standard edition has no internet access and does not have this feature.

## Without an API key: through an AI chat (both editions)

The easiest way, and free: no API key and no paid plan, the free version of ChatGPT, Gemini or Claude is enough.

Under **Sort with an AI chat**, tap **Copy question**: Perihel puts the question with the names of your apps that are in no tab yet on the clipboard. Paste it in ChatGPT, Gemini, Claude or any other chat, copy the whole answer, paste it back in Perihel and tap **Show tabs**. You see the proposed tabs first, with **Apply** or **Cancel**. Perihel itself sends nothing, so this also works in the standard edition, and with the free versions of those chats. In a test with 65 apps, Claude and Gemini sorted best, ChatGPT a little less well.

## What is sent, and what it costs

- Only the names of the apps that are in no tab yet (or all apps, if every app already has a tab). Perihel shows you the list first and sends nothing before you tap **Send**.
- No contacts, messages, usage figures or anything else.
- You use your own API key, so the service bills you, not Perihel. One sort is a small request: with the online services it usually costs well under one cent. Some services have a free tier or starting credit.
- The key is stored encrypted on your phone (with the Android keystore) and is never part of a backup.

## Getting an API key

Websites change often; if a button has moved, look for "API keys" in the account menu.

### Claude (Anthropic)
1. Go to [platform.claude.com](https://platform.claude.com) and sign up or log in. This is a separate account from a Claude.ai subscription.
2. Add credit under **Billing** (prepaid; a subscription does not cover the API).
3. Open **API keys**, click **Create key**, give it a name such as "Perihel" and copy it. It is shown only once.
4. Default model in Perihel: `claude-opus-5-6`. This model needs the standard 30-day data retention on your account.

### ChatGPT (OpenAI)
1. Go to [platform.openai.com](https://platform.openai.com) (not chatgpt.com) and sign up or log in.
2. Add a payment method or prepaid credit under **Billing**. A ChatGPT Plus subscription does not cover the API.
3. Click **API keys** → **Create new secret key**, name it and copy it. It is shown only once.
4. Default model in Perihel: `gpt-6-luna`.

### Gemini (Google)
1. Go to [aistudio.google.com/apikey](https://aistudio.google.com/apikey) and log in with a Google account.
2. Click **Create API key** and copy it. New accounts get a project and a key after accepting the terms.
3. Default model in Perihel: `gemini-3.8-flash`. Check Google's pricing page for the free tier and its conditions.

### Mistral
1. Go to [console.mistral.ai](https://console.mistral.ai) and sign up or log in.
2. Choose a plan with API access and add a payment method under billing.
3. Open [API keys](https://console.mistral.ai/api-keys), click **New key**, give it a name and an expiry date, and copy it. It is shown only once.
4. Default model in Perihel: `mistral-small-latest`.

### OpenRouter (many models with one key)
1. Go to [openrouter.ai](https://openrouter.ai), log in and add credit.
2. Create a key under **Keys**.
3. In Perihel choose **Own server**, address `https://openrouter.ai/api/v1`, paste the key and type the model name as OpenRouter shows it (for example `mistralai/mistral-small`).

**Tip:** set a monthly spending limit in your account. Then a lost or leaked key can never cost much.

## Free and local: Ollama, LM Studio or Bionic on your computer

The app names then never leave your home network.

- **Ollama:** install it from [ollama.com](https://ollama.com), download a model (for example `ollama pull llama3.2`), and let it listen on your network by setting the environment variable `OLLAMA_HOST=0.0.0.0` before starting it. Address in Perihel: `http://<your-computer's-IP>:11434/v1`.
- **LM Studio:** download a model, open the **Developer** tab, start the server and turn on **Serve on local network**. Address in Perihel: `http://<your-computer's-IP>:1234/v1`.

- **Bionic:** turn on the **Local API server** and use its base URL in the OpenAI format, the one that ends in `/v1`.

Any other program with a server in the OpenAI format works the same way. Leave the key empty (unless the server asks for one) and type the model name exactly as the program shows it. **Which model:** measured on a home computer with an RTX 3080 Ti (12 GB) through Bionic, December 2026, sorting about 20 to 40 apps:

| Model | Time | Result |
|---|---|---|
| `gemma-4-12b-qat`, tuned (see below) | about 25 s | Best: 5 clear tabs, every app placed |
| `deepseek-r1-distill-qwen-14b` | about 1¾ min | Very good: 6 clear tabs, none with a single app |
| `gemma-4-12b-qat`, default settings | about 3 min | Good: 5 sensible tabs |
| `qwen2.5-14b-instruct-1m` | about 15 s | Good, fast alternative: 5 tabs, a few odd choices |
| `qwen2.5-coder-14b-instruct` | about 6 s | Usable: 5 tabs, a few apps left over |
| `qwen3-14b` (thinking off with `/no_think`) | about 4 s | Fair: fast but careless |
| `mistral-nemo-instruct-2407` | about 12 s | Fair: some apps in the wrong tab |
| `qwen3-14b` (thinking on) | about 3 min | Fair: one big catch-all tab |
| `phi-4` | about 20 s | Poor: wrong tabs, several apps left over |
| `mimo-v2.6-distill-qwen-9b` | about 1¾ min | Fair: some apps in the wrong tab |
| `llama-3.3-8b-instruct` | — | Not recommended: keeps writing until its limit, no usable answer |

Models that think first (DeepSeek R1, Gemma 4) sort best but by default spend over 90% of the time thinking. These server settings made Gemma 4 eight times faster with the same quality:

- **Reasoning budget** about 1024 tokens (instead of 8192).
- **Max concurrent predictions** 1, **context length** 8192, **GPU offload** maximum: then the whole model fits in the graphics card's memory.
- **Temperature** 0.3, and **limit response length** to 2048, so no model can keep writing forever.

Phone and computer must be on the same network, and the computer's firewall must allow the port. Away from home, a private network such as Tailscale works too: then use the computer's Tailscale address.

## Setting it up in Perihel

1. Open Perihel's settings → **App drawer** → **Tabs**.
2. Tap **AI service: …** under **Sort with AI**.
3. Pick the service, paste your key, and fill in the address (only for Own server). Leave **Model** empty to use the default shown in grey, or type another one.
4. Tap **Save**. Perihel shows the app names it will send; tap **Send**.
5. Look at the proposed tabs and tap **Apply**, or **Cancel** to keep everything as it was.

If it fails, Perihel shows the reason. Check the key, your credit and the internet connection, and type the model name exactly as the service or server shows it (for example `google/gemma-4-12b-qat` in Bionic): with a wrong name some servers answer with whatever model is loaded, or with a vague error. Perihel keeps the screen on while it waits, because a phone that goes to sleep drops the connection.

## Safety

- Never share your key; whoever has it can spend your credit.
- If you lose your phone or think the key leaked, delete it on the service's website and make a new one.
- To remove a key from Perihel, empty the key field and tap **Save**.
