package com.banktagarchitect;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LlmProvider
{
	OPENAI(
		"OpenAI",
		"https://api.openai.com/v1/chat/completions",
		"gpt-4.1",
		true
	),
	ANTHROPIC(
		"Anthropic (Claude)",
		"https://api.anthropic.com/v1/messages",
		"claude-sonnet-4-5",
		true
	),
	GEMINI(
		"Google Gemini",
		"https://generativelanguage.googleapis.com/v1beta/models",
		"gemini-2.5-pro",
		true
	),
	OPENROUTER(
		"OpenRouter",
		"https://openrouter.ai/api/v1/chat/completions",
		"anthropic/claude-sonnet-4-5",
		true
	),
	OLLAMA(
		"Ollama (Local)",
		"http://localhost:11434/api/chat",
		"qwen2.5:14b",
		false
	);

	private final String displayName;
	private final String defaultEndpoint;
	private final String defaultModel;
	private final boolean requiresApiKey;

	@Override
	public String toString()
	{
		return displayName;
	}
}
