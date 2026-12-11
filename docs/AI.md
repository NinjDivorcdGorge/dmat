# AI generation

The app reads its question prompt and output schema from the bundled assets. [Question prompt](../app/src/main/assets/generation-prompt.txt) · [Question schema](../app/src/main/assets/question-schema.json)

| Placeholder | Source |
| --- | --- |
| `{count}` | Two to four questions, based on the remaining space in an eight-question prefetch pool |
| `{difficulty}` | Preset values 3, 5, and 7, staggered as the archive grows |
| `{topics}` | One assignment per requested question. The app picks the least represented distinct topics in Room and randomizes ties. |
| `{sources}` | Bounded search excerpts for one assigned topic, if optional search is configured and within its quota |

The rotation balances Mathematics, Computer Science, Natural Sciences, Chemistry, Business, Economics, Social Sciences, Humanities, and a ninth slot for fields outside those subjects. For that slot, the app sends the eight exclusions and up to 12 recent selections to the model. It validates the returned field and search keywords, then passes the field to the question generator. The question keeps the field name for topic stats and the archive counts it toward the ninth slot. [Field-selection prompt](../app/src/main/assets/open-field-prompt.txt) · [Field-selection schema](../app/src/main/assets/open-field-schema.json)

Each question has a self-contained passage, four choices, a zero-based `answerIndex`, a worked explanation, and a `sourceIndex`. The model can add a table or bar chart when it helps answer the question. The app validates the figure and renders the caption, headers, and values on the device. It checks each returned question against the batch assignments and grades locally using the answer index chosen by the model. The passage and worked explanation let learners check the model's reasoning. A normalized prompt hash prevents duplicate prompts from entering the archive.

## Provider calls

| Provider | Model discovery | Generation |
| --- | --- | --- |
| Gemini | Authenticated `GET /v1beta/models` with pagination. Lists Gemini models reporting `generateContent` and filters specialized model families. | `POST /v1beta/{model}:generateContent` with `responseMimeType: application/json` and `responseJsonSchema` |
| OpenRouter | Authenticated `GET /api/v1/models/user`. Offers models reporting support for structured outputs. | `POST /api/v1/chat/completions` with `response_format.type: json_schema` |
| NVIDIA NIM | Authenticated `GET /v1/models` on the NVIDIA hosted endpoint. Filters model names associated with non-chat tasks. The catalogue may contain models whose inference access or structured output varies. | `POST /v1/chat/completions` with `response_format.type: json_schema`. A 400 or 422 triggers one attempt using `select_open_field` or `submit_questions` with the corresponding schema. |

The model picker defaults to the highest-ranked entry returned by the provider. Gemini Flash, free OpenRouter entries, and supported general-purpose NVIDIA models get ranking preference. Users can select another listed model before saving a key.

Selected Gemini Flash models use the minimal thinking level. The ranked OpenRouter Nemotron free model uses a 768-token reasoning budget and free routes require zero input and output prices. NVIDIA's ranked Nemotron Lightning model uses a 1,024-token reasoning budget and requests up to two questions per batch. Chat requests return complete responses for schema validation.

- A single coroutine mutex queues model discovery and refill across the app and background job.
- Refill uses short batches and caps generation at 20 recorded provider calls or 40,000 reported tokens per local day per provider. Field selection uses the same budget. If the field plan is invalid or only one request remains, the batch uses its named subjects.
- HTTP 429 and 5xx get at most two retries with exponential delay and jitter. A longer `Retry-After` is stored as a cooldown for the background queue.
- The usage display includes discovery, generation, and retry calls. Token values come from provider response metadata. Provider billing may count calls differently.
- Room retains previously generated questions across sessions and key changes. Lessons select distinct topics when available and rotate through unused or least recently served questions. The offline PDF bank remains available without a key.
- Requests include the chosen model and the prompt, topic, count, and difficulty values. They carry the user's provider key in the authentication header. The user's name, PDF, answers, and statistics stay on the device.

Provider references. [Gemini Models](https://ai.google.dev/api/models), [Gemini structured outputs](https://ai.google.dev/gemini-api/docs/structured-output), [OpenRouter structured outputs](https://openrouter.ai/docs/guides/features/structured-outputs), [NVIDIA NIM structured generation](https://docs.nvidia.com/nim/large-language-models/about-nim-llm/structured-generation.html).

## Web grounding

Tavily uses `POST /search` with basic search and up to three results. SerpApi uses `GET /search.json` and reads organic result snippets. When a batch includes a selected field, the app searches its field name and validated keywords. Other batches use a preset query for one topic. The model receives numbered excerpts and can cite one using a positive `sourceIndex` for that topic. The app validates the index and stores the title and HTTPS link from the search response. [Tavily Search API](https://docs.tavily.com/documentation/api-reference/endpoint/search) · [SerpApi Search API](https://serpapi.com/search-api)

Search shares the model client's one-at-a-time request queue. A provider receives at most one search attempt per batch and three attempts per day from this installation, including failed calls. The app reuses snippets for seven days. It honors `Retry-After` and pauses searches on quota or authentication errors. If search is unavailable, generation uses self-contained questions. Provider quotas include activity outside this app and can vary by account. [Tavily credits](https://docs.tavily.com/documentation/api-credits) · [SerpApi plans](https://serpapi.com/pricing)

## Study chat

Chat uses the active saved model and its provider key. Gemini uses `generateContent` and OpenRouter and NVIDIA NIM use `chat/completions`. A request includes up to 17 recent messages, including the new question, and a short tutor instruction. Chat shares the daily generation budget and request queue with General practice. The app keeps the latest 60 messages from completed exchanges on the device. Use **Clear chat** to delete the local conversation.

Attach up to three JPG, PNG, WebP, TXT, Markdown, or CSV files per message. Images require a vision-capable model. Image files can be up to 4 MB each and text files up to 20 KB. The selected provider receives the file contents on Send. Later messages include the chat text, and the transcript retains attachment names.
