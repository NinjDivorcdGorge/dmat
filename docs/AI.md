# AI generation

The app sends one generation prompt, stored verbatim in [generation-prompt.txt](../app/src/main/assets/generation-prompt.txt). The generated response follows [question-schema.json](../app/src/main/assets/question-schema.json). These are the files read at runtime.

| Placeholder | Source |
| --- | --- |
| `{count}` | Two to four questions, based on the remaining space in an eight-question prefetch pool |
| `{difficulty}` | Preset values 3, 5, and 7, staggered as the archive grows |
| `{topics}` | One assignment per requested question. The app picks the least represented distinct topics in Room and randomizes ties. |
| `{sources}` | Bounded search excerpts for one assigned topic, if optional search is configured and within its quota |

The eight topics are Mathematics, Computer Science, Natural Sciences, Chemistry, Business, Economics, Social Sciences, and Humanities. The client checks each returned topic against the batch assignments and accepts at most one question per topic in a batch.

Each question has a passage, four choices, a zero-based `answerIndex`, a worked explanation, and a `sourceIndex`. The model chooses the correct answer. The app checks lengths, choice uniqueness, and index bounds, then grades locally using the saved answer index. Search excerpts can support the reasoning. The answer can still be wrong and should be assessed against the passage and explanation. A normalized prompt hash prevents duplicate prompts from entering the archive.

## Provider calls

| Provider | Model discovery | Generation |
| --- | --- | --- |
| Gemini | Authenticated `GET /v1beta/models` with pagination. Lists Gemini models reporting `generateContent` and filters specialized model families. | `POST /v1beta/{model}:generateContent` with `responseMimeType: application/json` and `responseJsonSchema` |
| OpenRouter | Authenticated `GET /api/v1/models/user`. Offers models reporting support for structured outputs. | `POST /api/v1/chat/completions` with `response_format.type: json_schema` |
| NVIDIA NIM | Authenticated `GET /v1/models` on the NVIDIA hosted endpoint. Filters model names associated with non-chat tasks. The catalogue may contain models whose inference access or structured output varies. | `POST /v1/chat/completions` with `response_format.type: json_schema`. A 400 or 422 triggers one attempt using a required `submit_questions` function with the same schema. |

The model picker defaults to the highest-ranked entry returned by the provider. Gemini Flash, free OpenRouter entries, and supported general-purpose NVIDIA models get ranking preference. Users can select another listed model before saving a key.

Selected Gemini Flash models use the minimal thinking level. The ranked OpenRouter Nemotron free model uses a 768-token reasoning budget and free routes require zero input and output prices. NVIDIA's ranked Nemotron Lightning model uses a 1,024-token reasoning budget. Chat requests return complete responses for schema validation.

- A single coroutine mutex queues model discovery and refill across the app and background job.
- Refill uses short batches and caps generation at 20 recorded provider calls or 40,000 reported tokens per local day per provider. The token ceiling is checked before sending each call.
- HTTP 429 and 5xx get at most two retries with exponential delay and jitter. A longer `Retry-After` is stored as a cooldown for the background queue.
- The usage display includes discovery, generation, and retry calls. Token values come from provider response metadata. Provider billing may count calls differently.
- Room retains previously generated questions across sessions and key changes. Lessons select distinct topics when available and rotate through unused or least recently served questions. The offline PDF bank remains available without a key.
- Requests include the chosen model and the prompt, topic, count, and difficulty values. They carry the user's provider key in the authentication header. The user's name, PDF, answers, and statistics stay on the device.

Provider references. [Gemini Models](https://ai.google.dev/api/models), [Gemini structured outputs](https://ai.google.dev/gemini-api/docs/structured-output), [OpenRouter structured outputs](https://openrouter.ai/docs/guides/features/structured-outputs), [NVIDIA NIM structured generation](https://docs.nvidia.com/nim/large-language-models/about-nim-llm/structured-generation.html).

## Web grounding

Tavily uses `POST /search` with basic search and up to three results. SerpApi uses `GET /search.json` and reads organic result snippets. The app supplies a fixed academic query for one assigned topic. It sends only the query and provider parameters to search. The model receives the numbered excerpts and can cite a positive `sourceIndex` for that topic. The app validates the index and stores the title and HTTPS link from the search response. [Tavily Search API](https://docs.tavily.com/documentation/api-reference/endpoint/search) · [SerpApi Search API](https://serpapi.com/search-api)

Search shares the model client's one-at-a-time request queue. A provider receives at most one search attempt per batch and three attempts per day from this installation, including failed calls. The app reuses snippets for seven days. It honors `Retry-After` and pauses searches on quota or authentication errors. If search is unavailable, generation uses self-contained questions. Provider quotas include activity outside this app and can vary by account. [Tavily credits](https://docs.tavily.com/documentation/api-credits) · [SerpApi plans](https://serpapi.com/pricing)
