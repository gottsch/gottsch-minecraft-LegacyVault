package mod.gottsch.neo.legacyvault.core.util;

import net.minecraft.world.item.TooltipFlag;
import mod.gottsch.neo.legacyvault.core.LegacyVault;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.StringUtils;

import java.util.function.Consumer;

/**
 * 
 * @author Mark Gottschling on Nov 13, 2022
 *
 */
public class LangUtil {
	public static final String NEWLINE = "";
	public static final String INDENT2 = "  ";
	public static final String INDENT4 = "    ";
	
	/**
	 * 
	 * @param tooltip
	 * @param consumer
	 */
	public static void appendAdvancedHoverText(TooltipFlag flag, String modid, Consumer<Component> tooltip, Consumer<Consumer<Component>> consumer) {
		if (!flag.hasShiftDown()) {
			tooltip.accept(Component.literal(NEWLINE));
			tooltip.accept(Component.translatable(tooltip("hold_shift")).withStyle(ChatFormatting.GRAY));
			tooltip.accept(Component.literal(LangUtil.NEWLINE));
		}
		else {
			consumer.accept(tooltip);
		}
	}

    public static String name(String modid, String prefix, String suffix) {
    	return StringUtils.stripEnd(prefix.trim(), ".")
    			+ "."
    			+ modid
    			+ "."
    			+ StringUtils.stripStart(suffix.trim(), ".");
    }
    
    public static String item(String modid, String suffix) {
    	return name(modid, "item", suffix);
    }
    
    public static String tooltip(String modid, String suffix) {
    	return name(modid, "tooltip", suffix);
    }
    
    public static String screen(String modid, String suffix) {
    	return name(modid, "screen", suffix);
    }

	public static String chat(String modid, String suffix) {
		return name(modid, "chat", suffix);
	}
	
	public static void appendAdvancedHoverText(TooltipFlag flag, Consumer<Component> tooltip, Consumer<Consumer<Component>> consumer) {
		LangUtil.appendAdvancedHoverText(flag, LegacyVault.MOD_ID, tooltip, consumer);
	}
	
    public static String name(String prefix, String suffix) {
    	return name(LegacyVault.MOD_ID, prefix, suffix);
    }
    
    /**
     * 
     * @param suffix
     * @return
     */
    public static String item(String suffix) {
    	return name(LegacyVault.MOD_ID, "item", suffix);
    }
    
    public static String tooltip(String suffix) {
    	return name(LegacyVault.MOD_ID, "tooltip", suffix);
    }
    
    public static String screen(String suffix) {
    	return name(LegacyVault.MOD_ID, "screen", suffix);
    }

	public static String chat(String suffix) {
		return name(LegacyVault.MOD_ID, "chat", suffix);
	}
}
