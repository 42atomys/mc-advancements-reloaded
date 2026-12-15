package codes.atomys.advr;

import codes.atomys.advr.config.Configuration;
import codes.atomys.advr.utils.Utils;
import com.google.common.collect.Lists;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.CommonColors;

/**
 * Represents the progress of a specific criterion within an advancement.
 * This class provides methods to access the advancement, progress, and
 * criterion name, as well as to check if the criterion has been obtained
 * and to get the title and color of the criterion progress.
 */
public class ReloadedCriterionProgress {
  // Widgets rebuild their criteria on every progress update.
  private static final Set<String> WARNED_CRITERION_NAMES = ConcurrentHashMap.newKeySet();

  private final AdvancementNode advancementNode;
  private final AdvancementProgress progress;
  private Identifier criterion;

  private boolean obtained;
  private List<String> alreadyWarnedTranslations = Lists.newArrayList();

  /**
   * Represents the progress of a specific criterion within an advancement.
   *
   * @param advancementNode The advancement node to which the criterion
   *                        belongs.
   * @param progress        The overall progress of the advancement.
   * @param criterionName   The name of the criterion being tracked.
   */
  public ReloadedCriterionProgress(final AdvancementNode advancementNode, final AdvancementProgress progress,
      final String criterionName) {
    this.advancementNode = advancementNode;
    this.progress = progress;
    this.criterion = sanitizeResourceLocationString(criterionName);

    this.obtained = progress.getCriterion(criterionName).isDone();
  }

  /**
   * Gets the advancement node this criterion belongs to.
   *
   * @return the advancement node this criterion belongs to
   */
  public AdvancementNode getAdvancementNode() {
    return this.advancementNode;
  }

  /**
   * Gets the advancement this criterion belongs to.
   *
   * @return the advancement this criterion belongs to
   */
  public Advancement getAdvancement() {
    return this.advancementNode.holder().value();
  }

  /**
   * Gets the resource location of the advancement this criterion belongs to.
   *
   * @return the resource location of the advancement this criterion belongs to
   */
  public Identifier getResourceLocation() {
    return this.advancementNode.holder().id();
  }

  /**
   * Gets the progress of this criterion.
   *
   * @return the progress of this criterion
   */
  public AdvancementProgress getProgress() {
    return this.progress;
  }

  /**
   * Gets the title of this criterion progress. If the criterion has no name,
   * this will return an empty component.
   *
   * @return the title of this criterion progress
   */
  public Component getTitle() {
    return Component.nullToEmpty(this.criterion.toString());
  }

  /**
   * Gets the color of this criterion progress based on whether it has been
   * obtained.
   *
   * @return the color of this criterion progress
   */
  public int getColor() {
    return this.isObtained() ? CommonColors.GREEN : CommonColors.RED;
  }

  /**
   * Whether the criterion has been obtained.
   *
   * @return true if the criterion has been obtained, false otherwise
   */
  public boolean isObtained() {
    return this.obtained;
  }

  /**
   * Gets the human-readable name of the criterion.
   *
   * @return the human-readable name of the criterion
   */
  public Component getHumanCriterionName() {
    final String translationKey = this.getTranslationKey();

    switch (Configuration.criteriasTranslationMode) {
      case NONE:
        // No translation
        break;
      case ONLY_COMPATIBLE:
        // Only translate when compatible with mod
        return Component.translatableWithFallback(translationKey, this.criterion.getPath());
      case TRY_TO_TRANSLATE:
        // Try to translate all the time (try to translate as possible) but
        // can be a performance hit
        return Component.translatableWithFallback(translationKey, this.retrieveTranslationOnGame().getString());
      default:
        break;
    }

    return Component.literal(this.criterion.getPath());
  }

  /**
   * Gets the translation key for the criterion name. This is used for the
   * advancement sidebar. The key is formatted as
   * "advancements.{root-advancement-id}.{advancement-id}.criteria.{criterion-name>}"
   * <p>
   * This method will return an empty string if the translation key cannot be
   * retrieved.
   * </p>
   *
   * @return the translation key for the criterion name
   */
  public String getTranslationKey() {
    final String criterionName = this.criterion.getPath();

    final List<String> parts = List.of(
        "advancements",
        this.getAdvancementCategory(),
        this.getAdvancementIdentifier(),
        "criteria",
        criterionName);

    return parts.stream()
        .filter(part -> part != null && !part.isEmpty()) // Remove null or empty elements
        .collect(Collectors.joining("."));
  }

  /**
   * Retrieves the identifier of the advancement for the current criterion.
   * This is used to get the translation key for the criterion name in the
   * sidebar.
   *
   * @return the identifier of the advancement
   */
  private String getAdvancementIdentifier() {

    final Identifier locationId = this.getResourceLocation();
    final String path = locationId.getPath();

    final String[] pathSegments = path.split("/");
    if (pathSegments.length == 0) {
      Utils.LOGGER.warn("advancement cannot be retrieved from the path: " + path);
      return "";
    }

    return pathSegments[pathSegments.length - 1];
  }

  /**
   * Retrieves the category of the advancement for the current criterion.
   * The category are the root advancement of the advancement if there is one.
   * This is used to get the translation key for the criterion name in the
   * sidebar.
   *
   * @return the category of the advancement
   */
  private String getAdvancementCategory() {
    final Identifier locationId = this.getAdvancementNode().root().holder().id();
    final String path = locationId.getPath();

    if (!path.contains("/")) {
      return "";
    }

    final String[] pathSegments = path.split("/");
    if (pathSegments.length >= 2) {
      return pathSegments[pathSegments.length - 2];
    }

    return "";
  }

  private Component retrieveTranslationOnGame() {
    final String criterionNamespace = this.criterion.getNamespace();
    final String criteria = this.criterion.getPath();

    // Try to translate the name by finding the item in the namespace and the
    // default namespace (if not the same as the namespace).
    final List<String> namespaces = Lists.newArrayList(criterionNamespace);
    if (!criterionNamespace.equals("minecraft")) {
      namespaces.add("minecraft");
    }

    // CHECKSTYLE:OFF
    final String[] keyTypes = { "biome", "block", "color", "container", "effect", "enchantment", "entity", "instrument",
        "item", "jukebox_song", "painting", "stat" };
    // CHECKSTYLE:ON

    for (final String namespace : namespaces) {
      for (final String keyType : keyTypes) {
        // Special case for paintings since they have a different translation key
        final String translationKey = keyType + "." + namespace + "." + criteria
            + (keyType == "painting" ? ".title" : "");
        final Component translation = Component.translatable(translationKey);
        if (!translation.getString().equals(translationKey)) {
          translation.getStyle().withItalic(true).applyTo(translation.getStyle());
          return translation;
        }
      }
    }

    // If no translation was found, log a warning and return the original
    // criterion name.
    if (this.alreadyWarnedTranslations.contains(criteria)) {
      return Component.literal(criteria);
    }

    // Log a warning if the translation was not found on the first try.
    Utils.LOGGER.warn(
        "Unable to translate {} to a more meaningful name, adding as is, performance may be degraded. You can add your own translation for this criterion by adding the translation key: `{}`.",
        criteria, this.getTranslationKey());
    this.alreadyWarnedTranslations.add(criteria);

    // Return the original criterion name if no translation was found
    return Component.literal(criteria);
  }

  /**
   * Builds an identifier from a criterion name.
   * <p>
   * Criterion names are free-form strings, so a name that is not a valid
   * identifier is turned into one: the namespace is the text before the first
   * colon and the path the text after the last one, which keeps
   * {@code autumnity:autumnity:maple_forest} translatable as
   * {@code autumnity:maple_forest}. Any remaining invalid character becomes an
   * underscore.
   * </p>
   *
   * @param name the criterion name
   * @return an identifier for the criterion name
   */
  private static Identifier sanitizeResourceLocationString(final String name) {
    final String lowerName = name.toLowerCase(Locale.ROOT);
    final Identifier parsed = Identifier.tryParse(lowerName);
    if (parsed != null) {
      return parsed;
    }

    final int firstSeparator = lowerName.indexOf(Identifier.NAMESPACE_SEPARATOR);
    final String namespace = firstSeparator < 0 ? Identifier.DEFAULT_NAMESPACE
        : replaceInvalidChars(lowerName.substring(0, firstSeparator), true);
    final String path = replaceInvalidChars(
        lowerName.substring(lowerName.lastIndexOf(Identifier.NAMESPACE_SEPARATOR) + 1), false);

    final Identifier sanitized = Identifier.fromNamespaceAndPath(
        namespace.isEmpty() ? Identifier.DEFAULT_NAMESPACE : namespace, path);
    if (WARNED_CRITERION_NAMES.add(name)) {
      Utils.LOGGER.warn("Criterion name `{}` is not a valid identifier, displaying it as `{}`", name, sanitized);
    }
    return sanitized;
  }

  private static String replaceInvalidChars(final String value, final boolean namespace) {
    final StringBuilder builder = new StringBuilder(value.length());
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      final boolean valid = Identifier.validPathChar(c) && !(namespace && c == '/');
      builder.append(valid ? c : '_');
    }
    return builder.toString();
  }
}
