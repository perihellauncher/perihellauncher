# De lade sorteren met AI

*English: [ai-sorting.md](ai-sorting.md)*

De volledige versie van Perihel kan een AI-dienst vragen om je apps in tabs te verdelen. Dat is optioneel en staat uit tot je het instelt. De standaardversie heeft geen internettoegang en heeft deze functie niet.

## Zonder API-sleutel: via een AI-chat (beide edities)

De eenvoudigste manier, en gratis: geen API-sleutel en geen betaald abonnement, de gratis versie van ChatGPT, Gemini of Claude volstaat.

Tik onder **Sorteren via een AI-chat** op **Vraag kopiëren**: Perihel zet de vraag met de namen van je apps die nog in geen tab zitten op het klembord. Plak ze in ChatGPT, Gemini, Claude of een andere chat, kopieer het volledige antwoord, plak het terug in Perihel en tik **Tabs tonen**. Je ziet eerst de voorgestelde tabs, met **Toepassen** of **Annuleren**. Perihel zelf verstuurt niets, dus dit werkt ook in de standaardversie en met de gratis versies van die chats. In een test met 65 apps deelden Claude en Gemini het best in, ChatGPT iets minder goed.

## Wat er verstuurd wordt, en wat het kost

- Alleen de namen van de apps die nog in geen tab zitten (of alle apps, als elke app al een tab heeft). Perihel toont je eerst de lijst en verstuurt niets voor je op **Versturen** tikt.
- Geen contacten, berichten, gebruikscijfers of iets anders.
- Je gebruikt je eigen API-sleutel, dus de dienst rekent af met jou, niet met Perihel. Eén keer sorteren is een kleine vraag: bij de online diensten kost dat meestal ruim minder dan een cent. Sommige diensten hebben een gratis laag of starttegoed.
- De sleutel wordt versleuteld op je telefoon bewaard (met de Android-keystore) en zit nooit in een back-up.

## Een API-sleutel aanmaken

Websites veranderen vaak. Staat een knop ergens anders, zoek dan naar "API keys" in het accountmenu.

### Claude (Anthropic)
1. Ga naar [platform.claude.com](https://platform.claude.com) en maak een account of log in. Dat is een ander account dan een Claude.ai-abonnement.
2. Zet tegoed op je account onder **Billing** (vooraf betalen; een abonnement dekt de API niet).
3. Open **API keys**, klik **Create key**, geef hem een naam zoals "Perihel" en kopieer hem. Hij wordt maar één keer getoond.
4. Standaardmodel in Perihel: `claude-opus-5-6`. Dit model vraagt de standaard gegevensbewaring van 30 dagen op je account.

### ChatGPT (OpenAI)
1. Ga naar [platform.openai.com](https://platform.openai.com) (niet chatgpt.com) en maak een account of log in.
2. Voeg een betaalmethode of vooraf betaald tegoed toe onder **Billing**. Een ChatGPT Plus-abonnement dekt de API niet.
3. Klik **API keys** → **Create new secret key**, geef een naam en kopieer de sleutel. Hij wordt maar één keer getoond.
4. Standaardmodel in Perihel: `gpt-6-luna`.

### Gemini (Google)
1. Ga naar [aistudio.google.com/apikey](https://aistudio.google.com/apikey) en log in met een Google-account.
2. Klik **Create API key** en kopieer de sleutel. Nieuwe accounts krijgen een project en een sleutel na het aanvaarden van de voorwaarden.
3. Standaardmodel in Perihel: `gemini-3.8-flash`. Kijk op de prijspagina van Google voor de gratis laag en de voorwaarden.

### Mistral
1. Ga naar [console.mistral.ai](https://console.mistral.ai) en maak een account of log in.
2. Kies een abonnement met API-toegang en voeg een betaalmethode toe.
3. Open [API keys](https://console.mistral.ai/api-keys), klik **New key**, geef een naam en een vervaldatum, en kopieer de sleutel. Hij wordt maar één keer getoond.
4. Standaardmodel in Perihel: `mistral-small-latest`.

### OpenRouter (veel modellen met één sleutel)
1. Ga naar [openrouter.ai](https://openrouter.ai), log in en zet tegoed op je account.
2. Maak een sleutel onder **Keys**.
3. Kies in Perihel **Eigen server**, adres `https://openrouter.ai/api/v1`, plak de sleutel en typ de modelnaam zoals OpenRouter hem toont (bijvoorbeeld `mistralai/mistral-small`).

**Tip:** stel in je account een maandelijkse uitgavelimiet in. Dan kan een verloren of uitgelekte sleutel nooit veel kosten.

## Gratis en lokaal: Ollama, LM Studio of Bionic op je computer

De app-namen verlaten dan je thuisnetwerk niet.

- **Ollama:** installeer het via [ollama.com](https://ollama.com), download een model (bijvoorbeeld `ollama pull llama3.2`) en laat het op je netwerk luisteren door de omgevingsvariabele `OLLAMA_HOST=0.0.0.0` in te stellen voor je het start. Adres in Perihel: `http://<IP-adres-van-je-computer>:11434/v1`.
- **LM Studio:** download een model, open het tabblad **Developer**, start de server en zet **Serve on local network** aan. Adres in Perihel: `http://<IP-adres-van-je-computer>:1234/v1`.

- **Bionic:** zet de **Local API server** aan en gebruik de basis-URL in het OpenAI-formaat, die eindigt op `/v1`.

Elk ander programma met een server in het OpenAI-formaat werkt op dezelfde manier. Laat de sleutel leeg (tenzij de server er een vraagt) en typ de modelnaam precies zoals het programma hem toont. **Welk model:** gemeten op een thuiscomputer met een RTX 3080 Ti (12 GB) via Bionic, december 2026, bij het sorteren van zo'n 20 tot 40 apps:

| Model | Tijd | Resultaat |
|---|---|---|
| `gemma-4-12b-qat`, afgesteld (zie hieronder) | ongeveer 25 s | Beste: 5 duidelijke tabs, elke app ingedeeld |
| `deepseek-r1-distill-qwen-14b` | ongeveer 1¾ min | Zeer goed: 6 duidelijke tabs, geen enkele met één app |
| `gemma-4-12b-qat`, standaardinstellingen | ongeveer 3 min | Goed: 5 logische tabs |
| `qwen2.5-14b-instruct-1m` | ongeveer 15 s | Goed, snel alternatief: 5 tabs, enkele vreemde keuzes |
| `qwen2.5-coder-14b-instruct` | ongeveer 6 s | Bruikbaar: 5 tabs, enkele apps blijven over |
| `qwen3-14b` (nadenken uit met `/no_think`) | ongeveer 4 s | Matig: snel maar slordig |
| `mistral-nemo-instruct-2407` | ongeveer 12 s | Matig: sommige apps in de verkeerde tab |
| `qwen3-14b` (nadenken aan) | ongeveer 3 min | Matig: één grote verzameltab |
| `phi-4` | ongeveer 20 s | Slecht: verkeerde tabs, meerdere apps blijven over |
| `mimo-v2.6-distill-qwen-9b` | ongeveer 1¾ min | Matig: sommige apps in de verkeerde tab |
| `llama-3.3-8b-instruct` | — | Afgeraden: schrijft door tot zijn limiet, geen bruikbaar antwoord |

Modellen die eerst nadenken (DeepSeek R1, Gemma 4) delen het best in, maar besteden standaard meer dan 90% van de tijd aan nadenken. Met deze serverinstellingen werd Gemma 4 acht keer sneller, met dezelfde kwaliteit:

- **Reasoning budget** ongeveer 1024 tokens (in plaats van 8192).
- **Max concurrent predictions** 1, **context length** 8192, **GPU offload** maximum: dan past het hele model in het geheugen van de grafische kaart.
- **Temperature** 0,3, en **limit response length** op 2048, zodat geen enkel model eindeloos kan doorschrijven.

Telefoon en computer moeten op hetzelfde netwerk zitten, en de firewall van de computer moet de poort doorlaten. Buitenshuis werkt een privénetwerk zoals Tailscale ook: gebruik dan het Tailscale-adres van de computer.

## Instellen in Perihel

1. Open de instellingen van Perihel → **App-lade** → **Tabs**.
2. Tik op **AI-dienst: …** onder **Sorteren met AI**.
3. Kies de dienst, plak je sleutel en vul het adres in (alleen bij Eigen server). Laat **Model** leeg voor het grijze standaardmodel, of typ een ander.
4. Tik **Opslaan**. Perihel toont de app-namen die het zal versturen; tik **Versturen**.
5. Bekijk de voorgestelde tabs en tik **Toepassen**, of **Annuleren** om alles te laten zoals het was.

Lukt het niet, dan toont Perihel de reden. Controleer de sleutel, je tegoed en de internetverbinding, en typ de modelnaam precies zoals de dienst of server hem toont (bijvoorbeeld `google/gemma-4-12b-qat` in Bionic): met een verkeerde naam antwoorden sommige servers met het model dat toevallig geladen is, of met een vage fout. Perihel houdt het scherm aan tijdens het wachten, want een telefoon in slaapstand verbreekt de verbinding.

## Veiligheid

- Deel je sleutel met niemand: wie hem heeft, kan je tegoed opmaken.
- Ben je je telefoon kwijt of denk je dat de sleutel uitgelekt is, verwijder hem dan op de website van de dienst en maak een nieuwe.
- Om een sleutel uit Perihel te halen: maak het sleutelveld leeg en tik **Opslaan**.
