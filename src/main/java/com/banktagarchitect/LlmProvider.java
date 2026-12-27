package com.banktagarchitect;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LlmProvider
{
	HOSTED(
		"BankMaxxing Hosted (No API Key)",
		"https://bankmaxxing-api-900045045030.us-east1.run.app/api/generate",
		"hosted-default",
		false
	),
	GEMINI(
		"Google Gemini (BYOK)",
		"https://generativelanguage.googleapis.com/v1beta/models",
		"gemini-2.5-flash-lite",
		true
	),
	OPENROUTER(
		"OpenRouter (BYOK)",
		"https://openrouter.ai/api/v1/chat/completions",
		"deepseek/deepseek-v4.1-flash",
		true
	),
	OPENAI(
		"OpenAI (BYOK)",
		"https://api.openai.com/v1/chat/completions",
		"gpt-4.1-mini",
		true
	),
	ANTHROPIC(
		"Anthropic Claude (BYOK)",
		"https://api.anthropic.com/v1/messages",
		"claude-sonnet-4-5",
		true
	),
	OLLAMA(
		"Ollama (Local — Free)",
		"http://localhost:11434/api/chat",
		"qwen2.5:14b",
		false
	);

	private final String displayName;
	private final String defaultEndpoint;
	private final String defaultModel;
	private final boolean requiresApiKey;

	public boolean isExternalCloud()
	{
		return this != OLLAMA;
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
