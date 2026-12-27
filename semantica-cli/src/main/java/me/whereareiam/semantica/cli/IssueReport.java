package me.whereareiam.semantica.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.semantica.issue.Issue;

import java.io.IOException;
import java.util.List;

/**
 * The issues a check found as JSON, for a program that goes on with them.
 *
 * <pre>{@code
 * {
 *   "issues": [
 *     {
 *       "severity": "error",
 *       "kind": "argument-mismatch",
 *       "key": "website.home.unit",
 *       "locale": "ru",
 *       "layer": "file:translations",
 *       "origin": "ru/website/home.json",
 *       "detail": "Never shows {count}, which the default locale always shows"
 *     }
 *   ]
 * }
 * }</pre>
 *
 * <p>Every issue has every field; one it does not have, such as the key of an issue with a whole file, is
 * {@code null}.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class IssueReport {
	private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

	/**
	 * Writes issues as JSON, in the order given.
	 *
	 * @param issues the issues
	 * @return the report's bytes
	 */
	static byte[] write(List<Issue> issues) {
		ObjectNode root = MAPPER.createObjectNode();
		ArrayNode list = root.putArray("issues");
		for (Issue issue : issues) {
			list.addObject()
					.put("severity", severity(issue))
					.put("kind", issue.getKind().getId())
					.put("key", issue.getKey())
					.put("locale", issue.getLocale() == null ? null : issue.getLocale().toLanguageTag())
					.put("layer", issue.getLayer())
					.put("origin", issue.getOrigin())
					.put("detail", issue.getDetail());
		}

		try {
			return MAPPER.writeValueAsBytes(root);
		} catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	/**
	 * Returns how serious an issue is, as a check names it.
	 *
	 * @param issue the issue
	 * @return {@code error} or {@code warning}
	 */
	static String severity(Issue issue) {
		return issue.getKind().getSeverity() == Issue.Severity.ERROR ? "error" : "warning";
	}
}
