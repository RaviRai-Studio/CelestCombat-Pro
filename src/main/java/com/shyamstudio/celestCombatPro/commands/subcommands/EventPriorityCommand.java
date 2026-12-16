package com.shyamstudio.celestCombatPro.commands.subcommands;

import com.shyamstudio.celestCombatPro.CelestCombatPro;
import com.shyamstudio.celestCombatPro.commands.BaseCommand;
import com.shyamstudio.celestCombatPro.configs.EventPriorityManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventPriority;

import java.util.Locale;
import java.util.Map;

/**
 * Command to display current event priorities for debugging
 */
public class EventPriorityCommand extends BaseCommand {
    
    public EventPriorityCommand(CelestCombatPro plugin) {
        super(plugin);
    }
    
    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("celestcombat.admin.eventpriority")) {
            sender.sendMessage(Component.text("You don't have permission to use this command.", NamedTextColor.RED));
            return true;
        }
        
        EventPriorityManager priorityManager = plugin.getCombatManager().getEventPriorityManager();
        
        sender.sendMessage(Component.text("=== CelestCombat Event Priorities ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Current event handler priorities:", NamedTextColor.YELLOW));
        sender.sendMessage(Component.empty());
        
        // Show configured priorities
        Map<String, EventPriority> currentPriorities = priorityManager.getCurrentPriorities();
        for (Map.Entry<String, EventPriority> entry : currentPriorities.entrySet()) {
            String eventType = entry.getKey();
            EventPriority priority = entry.getValue();
            
            sender.sendMessage(priorityLine(formatEventType(eventType), priority));
        }
        
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("Priority order: LOWEST → LOW → NORMAL → HIGH → HIGHEST", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Use /celestcombat reload to apply config changes", NamedTextColor.GRAY));
        
        // Show registered handlers if debug is enabled
        if (plugin.getConfig().getBoolean("debug", false)) {
            sender.sendMessage(Component.empty());
            sender.sendMessage(Component.text("=== Registered Dynamic Handlers ===", NamedTextColor.AQUA));
            Map<String, EventPriority> registeredHandlers = plugin.getDynamicEventHandler().getRegisteredHandlers();
            for (Map.Entry<String, EventPriority> entry : registeredHandlers.entrySet()) {
                sender.sendMessage(priorityLine(entry.getKey(), entry.getValue()));
            }
        }
        
        return true;
    }
    
    private String formatEventType(String eventType) {
        // Convert snake_case to Title Case
        String[] words = eventType.split("_");
        StringBuilder formatted = new StringBuilder();
        
        for (int i = 0; i < words.length; i++) {
            if (i > 0) formatted.append(" ");
            formatted.append(words[i].substring(0, 1).toUpperCase(Locale.ROOT))
                     .append(words[i].substring(1).toLowerCase(Locale.ROOT));
        }
        
        return formatted.toString();
    }
    
    private Component priorityLine(String label, EventPriority priority) {
        return Component.text("• " + label + ": ", NamedTextColor.WHITE)
                .append(Component.text(priority.name(), getPriorityColor(priority)));
    }

    private NamedTextColor getPriorityColor(EventPriority priority) {
        return switch (priority) {
            case LOWEST -> NamedTextColor.DARK_RED;
            case LOW -> NamedTextColor.RED;
            case NORMAL -> NamedTextColor.YELLOW;
            case HIGH -> NamedTextColor.GREEN;
            case HIGHEST -> NamedTextColor.DARK_GREEN;
            default -> NamedTextColor.WHITE;
        };
    }
    
    public String getDescription() {
        return "Display current event handler priorities";
    }
    
    public String getUsage() {
        return "/celestcombat eventpriority";
    }
    
    @Override
    public String getPermission() {
        return "celestcombat.admin.eventpriority";
    }
    
    @Override
    public boolean isPlayerOnly() {
        return false; // Can be used by console
    }
}