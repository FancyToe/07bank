package com.banktagarchitect.llm;

import com.banktagarchitect.BankTagArchitectConfig;
import com.banktagarchitect.LlmProvider;
import com.banktagarchitect.model.BankItem;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class LlmClient
{
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

	private final OkHttpClient httpClient;
	private final Gson gson;

	public LlmClient(OkHttpClient baseClient, Gson gson)
	{
		this.httpClient = baseClient.newBuilder()
			.connectTimeout(30, TimeUnit.SECONDS)
			.readTimeout(180, TimeUnit.SECONDS)
			.writeTimeout(60, TimeUnit.SECONDS)
			.build();
		this.gson = gson;
	}

	public String generateRawJson(
		BankTagArchitectConfig config,
		String systemPrompt,
		String userPrompt,
		List<BankItem> bankItems,
		List<String> selectedActivities,
		String customPrompt
	) throws IOException
	{
		LlmProvider provider = config.provider();
		String apiKey = config.apiKey() == null ? "" : config.apiKey().trim();

		if (provider.isExternalCloud() && !config.externalConsent())
		{
			throw new IllegalStateException(
				"Please enable 'Consent to send bank list to LLM' in Bank Tag Architect settings first."
			);
		}
		if (provider.isRequiresApiKey() && apiKey.isEmpty())
		{
			throw new IllegalStateException(
				"API Key is required for " + provider.getDisplayName()
					+ ". Set it in plugin settings or switch to BankMaxxing Hosted / Ollama."
			);
		}

		String model = (config.modelOverride() != null && !config.modelOverride().trim().isEmpty())
			? config.modelOverride().trim()
			: provider.getDefaultModel();

		String endpoint = (config.endpointOverride() != null && !config.endpointOverride().trim().isEmpty())
			? config.endpointOverride().trim()
			: provider.getDefaultEndpoint();

		switch (provider)
		{
			case HOSTED:
				return callHosted(endpoint, config, bankItems, selectedActivities, customPrompt);
			case OPENAI:
			case OPENROUTER:
				return callOpenAiCompatible(endpoint, apiKey, model, systemPrompt, userPrompt, provider == LlmProvider.OPENROUTER);
			case ANTHROPIC:
				return callAnthropic(endpoint, apiKey, model, systemPrompt, userPrompt);
			case GEMINI:
				return callGemini(endpoint, apiKey, model, systemPrompt, userPrompt);
			case OLLAMA:
				return callOllama(endpoint, model, systemPrompt, userPrompt);
			default:
				throw new IllegalArgumentException("Unsupported LLM provider: " + provider);
		}
	}

	private String callHosted(
		String endpoint,
		BankTagArchitectConfig config,
		List<BankItem> bankItems,
		List<String> selectedActivities,
		String customPrompt
	) throws IOException
	{
		JsonObject body = new JsonObject();
		JsonArray itemsArr = new JsonArray();
		for (BankItem item : bankItems)
		{
			JsonObject obj = new JsonObject();
			obj.addProperty("id", item.getId());
			obj.addProperty("name", item.getName());
			obj.addProperty("quantity", item.getQuantity());
			itemsArr.add(obj);
		}
		body.add("bankItems", itemsArr);

		JsonArray actArr = new JsonArray();
		for (String act : selectedActivities)
		{
			actArr.add(act);
		}
		body.add("activities", actArr);
		body.addProperty("customPrompt", customPrompt == null ? "" : customPrompt.trim());
		body.addProperty("layoutStyle", config.layoutStyle().name());
		body.addProperty("includeStorageTabs", config.includeStorageTabs());
		body.addProperty("runePouchInAllLoadouts", config.runePouchInAllLoadouts());

		Request req = new Request.Builder()
			.url(endpoint)
			.header("Content-Type", "application/json")
			.post(RequestBody.create(JSON, gson.toJson(body)))
			.build();

		return execute(req);
	}

	private String callOpenAiCompatible(
		String endpoint,
		String apiKey,
		String model,
		String systemPrompt,
		String userPrompt,
		boolean isOpenRouter
	) throws IOException
	{
		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.addProperty("temperature", 0.2);

		JsonObject responseFormat = new JsonObject();
		responseFormat.addProperty("type", "json_object");
		body.add("response_format", responseFormat);

		JsonArray messages = new JsonArray();
		messages.add(chatMessage("system", systemPrompt));
		messages.add(chatMessage("user", userPrompt));
		body.add("messages", messages);

		Request.Builder req = new Request.Builder()
			.url(endpoint)
			.header("Authorization", "Bearer " + apiKey)
			.header("Content-Type", "application/json")
			.post(RequestBody.create(JSON, gson.toJson(body)));

		if (isOpenRouter)
		{
			req.header("HTTP-Referer", "https://runelite.net");
			req.header("X-Title", "RuneLite Bank Tag Architect");
		}

		String respBody = execute(req.build());
		JsonObject root = new JsonParser().parse(respBody).getAsJsonObject();
		return root.getAsJsonArray("choices")
			.get(0).getAsJsonObject()
			.getAsJsonObject("message")
			.get("content").getAsString();
	}

	private String callAnthropic(
		String endpoint,
		String apiKey,
		String model,
		String systemPrompt,
		String userPrompt
	) throws IOException
	{
		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.addProperty("max_tokens", 8192);
		body.addProperty("temperature", 0.2);
		body.addProperty("system", systemPrompt);

		JsonArray messages = new JsonArray();
		messages.add(chatMessage("user", userPrompt));
		body.add("messages", messages);

		Request req = new Request.Builder()
			.url(endpoint)
			.header("x-api-key", apiKey)
			.header("anthropic-version", "2023-06-01")
			.header("Content-Type", "application/json")
			.post(RequestBody.create(JSON, gson.toJson(body)))
			.build();

		String respBody = execute(req);
		JsonObject root = new JsonParser().parse(respBody).getAsJsonObject();
		return root.getAsJsonArray("content")
			.get(0).getAsJsonObject()
			.get("text").getAsString();
	}

	private String callGemini(
		String baseEndpoint,
		String apiKey,
		String model,
		String systemPrompt,
		String userPrompt
	) throws IOException
	{
		String url = baseEndpoint.endsWith("/")
			? baseEndpoint + model + ":generateContent"
			: baseEndpoint + "/" + model + ":generateContent";

		JsonObject body = new JsonObject();

		JsonObject sysInstruction = new JsonObject();
		JsonArray sysParts = new JsonArray();
		JsonObject sysPart = new JsonObject();
		sysPart.addProperty("text", systemPrompt);
		sysParts.add(sysPart);
		sysInstruction.add("parts", sysParts);
		body.add("system_instruction", sysInstruction);

		JsonArray contents = new JsonArray();
		JsonObject userContent = new JsonObject();
		userContent.addProperty("role", "user");
		JsonArray userParts = new JsonArray();
		JsonObject userPart = new JsonObject();
		userPart.addProperty("text", userPrompt);
		userParts.add(userPart);
		userContent.add("parts", userParts);
		contents.add(userContent);
		body.add("contents", contents);

		JsonObject genConfig = new JsonObject();
		genConfig.addProperty("temperature", 0.2);
		genConfig.addProperty("responseMimeType", "application/json");
		body.add("generationConfig", genConfig);

		Request req = new Request.Builder()
			.url(url)
			.header("x-goog-api-key", apiKey)
			.header("Content-Type", "application/json")
			.post(RequestBody.create(JSON, gson.toJson(body)))
			.build();

		String respBody = execute(req);
		JsonObject root = new JsonParser().parse(respBody).getAsJsonObject();
		return root.getAsJsonArray("candidates")
			.get(0).getAsJsonObject()
			.getAsJsonObject("content")
			.getAsJsonArray("parts")
			.get(0).getAsJsonObject()
			.get("text").getAsString();
	}

	private String callOllama(
		String endpoint,
		String model,
		String systemPrompt,
		String userPrompt
	) throws IOException
	{
		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.addProperty("stream", false);
		body.addProperty("format", "json");

		JsonArray messages = new JsonArray();
		messages.add(chatMessage("system", systemPrompt));
		messages.add(chatMessage("user", userPrompt));
		body.add("messages", messages);

		Request req = new Request.Builder()
			.url(endpoint)
			.header("Content-Type", "application/json")
			.post(RequestBody.create(JSON, gson.toJson(body)))
			.build();

		String respBody = execute(req);
		JsonObject root = new JsonParser().parse(respBody).getAsJsonObject();
		return root.getAsJsonObject("message").get("content").getAsString();
	}

	private JsonObject chatMessage(String role, String content)
	{
		JsonObject msg = new JsonObject();
		msg.addProperty("role", role);
		msg.addProperty("content", content);
		return msg;
	}

	private String execute(Request request) throws IOException
	{
		try (Response response = httpClient.newCall(request).execute())
		{
			String body = response.body() != null ? response.body().string() : "";
			if (!response.isSuccessful())
			{
				String snippet = body.length() > 300 ? body.substring(0, 300) + "..." : body;
				throw new IOException("API error HTTP " + response.code() + ": " + snippet);
			}
			return body;
		}
	}
}
