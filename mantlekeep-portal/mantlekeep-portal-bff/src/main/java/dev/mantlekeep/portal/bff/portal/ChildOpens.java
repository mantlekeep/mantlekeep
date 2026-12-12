package dev.mantlekeep.portal.bff.portal;

import java.util.Map;
import java.util.Optional;

/**
 * What each child answered one person about what they may open, by
 * app id: an answer, or empty when the child did not answer in time (unknown). A component the map does not name
 * (no {@code opens} registered, or not asked) follows the portal's group rule alone. A child's answer can only take
 * a page away, never add one the groups refuse; a child that did not answer takes nothing away: unknown is not a no.
 */
public record ChildOpens(Map<String, Optional<OpensAnswer>> answers) {

    /** Nobody was asked: the group rule alone, as before {@code opens}. */
    public static final ChildOpens EVERYTHING = new ChildOpens(Map.of());

    public ChildOpens {
        answers = answers == null ? Map.of() : Map.copyOf(answers);
    }

    /** Whether the child lets the person open its view at {@code viewPath}; true unless it said no. */
    public boolean opens(String appId, String viewPath) {
        Optional<OpensAnswer> answer = answers.getOrDefault(appId, Optional.empty());
        return answer.map(said -> said.opens(viewPath)).orElse(true);
    }

    /** Whether the child was asked and did not answer: its pages stay, marked unknown. */
    public boolean silent(String appId) {
        return answers.containsKey(appId) && answers.get(appId).isEmpty();
    }
}
