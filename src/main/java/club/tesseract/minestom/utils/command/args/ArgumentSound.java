package club.tesseract.minestom.utils.command.args;

import club.tesseract.minestom.utils.command.suggestion.Suggestions;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.key.KeyPattern;
import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.command.builder.arguments.minecraft.registry.ArgumentRegistry;
import net.minestom.server.sound.SoundEvent;
import org.intellij.lang.annotations.RegExp;
import org.intellij.lang.annotations.Subst;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ArgumentSound extends ArgumentRegistry<SoundEvent> {

    static final @RegExp String NAMESPACE_PATTERN = "[a-z0-9_\\-.]+";
    static final @RegExp String VALUE_PATTERN = "[a-z0-9_\\-./]+";
    static final String FULL_REGEX = "(?:(" + NAMESPACE_PATTERN + ":)?|:)" + VALUE_PATTERN;

    Pattern SOUND_PATTERN = Pattern.compile(FULL_REGEX);
    Pattern SOUND_PATTERN_WITHOUT_NAMESPACE = Pattern.compile(VALUE_PATTERN);

    public ArgumentSound(@NotNull String id) {
        super(id);
        // Full ids, as vanilla: Suggestions.matches also tries the part after ':' and '.', so "mule" finds
        // minecraft:entity.mule.eat. Reading the range rather than the whole input works in any argument position.
        setSuggestionCallback((sender, context, suggestion) -> {
            for (SoundEvent sound : SoundEvent.values()) {
                Suggestions.add(suggestion, sound.key().asString());
            }
        });
    }




    @Override
    public ArgumentParserType parser() {
        return ArgumentParserType.RESOURCE_LOCATION;
    }

    @Override
    public SoundEvent getRegistry(@KeyPattern @NotNull String value) {
        Matcher fullNamespace = SOUND_PATTERN.matcher(value);
        Matcher withoutNamespace = SOUND_PATTERN_WITHOUT_NAMESPACE.matcher(value);
        if(fullNamespace.find()){
            @Subst("minecraft:entity.mule.eat") String keyString = fullNamespace.group();
            return SoundEvent.fromKey(Key.key(keyString));
        } else if (withoutNamespace.find()) {
            @Subst("minecraft:entity.mule.eat") String keyString = withoutNamespace.group();
            return SoundEvent.fromKey(Key.key(keyString));
        }

        return null;
    }


}
