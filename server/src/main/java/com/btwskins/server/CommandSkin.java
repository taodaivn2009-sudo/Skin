package com.btwskins.server;

import com.btwskins.common.SkinProtocol;
import net.minecraft.server.MinecraftServer;
import net.minecraft.src.CommandBase;
import net.minecraft.src.EntityPlayerMP;
import net.minecraft.src.EnumChatFormatting;
import net.minecraft.src.ICommandSender;

import java.util.List;
import java.util.Locale;

/**
 * Full /skin command suite for Minecraft 1.6.4 (BTW CE 3.1.1).
 *
 * Player commands:
 *   /skin <ten>
 *   /skin url <link.png>
 *   /skin clear | /skin reset
 *   /skin update
 *
 * OP / Console commands:
 *   /skin set <nguoi_choi> <ten|url>
 *   /skin clear <nguoi_choi>
 *   /skin reload
 */
public class CommandSkin extends CommandBase {

    @Override
    public String getCommandName() {
        return "skin";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/skin <ten | url <link.png> | clear | update | set <player> <ten|url> | reload>";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        ServerSkinManager manager = ServerSkinManager.getInstance();
        boolean isOp = isOperatorOrConsole(sender);

        if (args == null || args.length == 0) {
            sendHelp(sender, isOp);
            return;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        // /skin reload (OP / Console)
        if ("reload".equals(sub)) {
            if (!isOp) {
                ServerSkinManager.sendFeedback(sender, EnumChatFormatting.RED,
                        "[Skin] Ban khong co quyen OP de dung /skin reload.");
                return;
            }
            manager.reloadConfig();
            ServerSkinManager.sendFeedback(sender, EnumChatFormatting.GREEN,
                    "[Skin] Da tai lai config/btw-skins/config.json thanh cong!");
            return;
        }

        // /skin set <nguoi_choi> <ten|url> (OP / Console)
        if ("set".equals(sub)) {
            if (!isOp) {
                ServerSkinManager.sendFeedback(sender, EnumChatFormatting.RED,
                        "[Skin] Ban khong co quyen OP de dung /skin set.");
                return;
            }
            if (args.length < 3) {
                ServerSkinManager.sendFeedback(sender, EnumChatFormatting.YELLOW,
                        "[Skin] Cu phap: /skin set <nguoi_choi> <ten_tai_khoan | link.png>");
                return;
            }
            String targetPlayer = resolveOnlineOrExactName(args[1]);
            String skinArg = args[2];
            if (isHttpUrl(skinArg)) {
                manager.applySkinByUrlAsync(targetPlayer, skinArg, sender);
            } else {
                if (!SkinProtocol.isValidMinecraftUsername(skinArg)) {
                    ServerSkinManager.sendFeedback(sender, EnumChatFormatting.RED,
                            "[Skin] Ten skin khong hop le: " + skinArg);
                    return;
                }
                manager.applySkinByNameAsync(targetPlayer, skinArg, sender, true);
            }
            return;
        }

        // /skin clear [nguoi_choi] or /skin reset [nguoi_choi]
        if ("clear".equals(sub) || "reset".equals(sub)) {
            if (args.length >= 2) {
                if (!isOp) {
                    ServerSkinManager.sendFeedback(sender, EnumChatFormatting.RED,
                            "[Skin] Ban khong co quyen OP de go skin nguoi khac.");
                    return;
                }
                String targetPlayer = resolveOnlineOrExactName(args[1]);
                manager.clearPlayerSkin(targetPlayer, sender);
                return;
            }
            EntityPlayerMP player = asPlayerOrNotify(sender);
            if (player == null) {
                return;
            }
            if (!checkAndMarkCooldown(manager, player, isOp)) {
                return;
            }
            manager.clearPlayerSkin(player.username, sender);
            return;
        }

        // /skin update
        if ("update".equals(sub)) {
            EntityPlayerMP player = asPlayerOrNotify(sender);
            if (player == null) {
                return;
            }
            if (!checkAndMarkCooldown(manager, player, isOp)) {
                return;
            }
            manager.forceUpdateSkinAsync(player.username, sender);
            return;
        }

        // /skin url <link.png>
        if ("url".equals(sub)) {
            EntityPlayerMP player = asPlayerOrNotify(sender);
            if (player == null) {
                return;
            }
            if (args.length < 2) {
                ServerSkinManager.sendFeedback(sender, EnumChatFormatting.YELLOW,
                        "[Skin] Cu phap: /skin url <link_anh_png>");
                return;
            }
            if (!checkAndMarkCooldown(manager, player, isOp)) {
                return;
            }
            manager.applySkinByUrlAsync(player.username, args[1], sender);
            return;
        }

        // /skin <ten>
        EntityPlayerMP player = asPlayerOrNotify(sender);
        if (player == null) {
            return;
        }
        String skinName = args[0];
        if (!SkinProtocol.isValidMinecraftUsername(skinName)) {
            ServerSkinManager.sendFeedback(sender, EnumChatFormatting.RED,
                    "[Skin] Ten tai khoan khong hop le (1-16 ky tu chu/so/_).");
            return;
        }
        if (!checkAndMarkCooldown(manager, player, isOp)) {
            return;
        }
        manager.applySkinByNameAsync(player.username, skinName, sender, false);
    }

    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            if (isOperatorOrConsole(sender)) {
                return getListOfStringsMatchingLastWord(args, "url", "clear", "reset", "update", "set", "reload");
            }
            return getListOfStringsMatchingLastWord(args, "url", "clear", "reset", "update");
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (("set".equals(sub) || "clear".equals(sub) || "reset".equals(sub)) && isOperatorOrConsole(sender)) {
                MinecraftServer server = MinecraftServer.getServer();
                if (server != null) {
                    return getListOfStringsMatchingLastWord(args, server.getAllUsernames());
                }
            }
        }
        return null;
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        if (args.length > 0) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if ("set".equals(sub) || "clear".equals(sub) || "reset".equals(sub)) {
                return index == 1;
            }
        }
        return false;
    }

    private static boolean checkAndMarkCooldown(ServerSkinManager manager, EntityPlayerMP player, boolean isOp) {
        long remaining = manager.getRemainingCooldownSeconds(player.username, isOp);
        if (remaining > 0) {
            ServerSkinManager.sendFeedback(player, EnumChatFormatting.RED,
                    "[Skin] Vui long cho " + remaining + " giay nua truoc khi doi skin.");
            return false;
        }
        if (!isOp) {
            manager.markCooldown(player.username);
        }
        return true;
    }

    private static EntityPlayerMP asPlayerOrNotify(ICommandSender sender) {
        if (sender instanceof EntityPlayerMP) {
            return (EntityPlayerMP) sender;
        }
        ServerSkinManager.sendFeedback(sender, EnumChatFormatting.YELLOW,
                "[Skin] Tu console hay dung: /skin set <nguoi_choi> <ten|url>, /skin clear <nguoi_choi>, hoac /skin reload.");
        return null;
    }

    private static boolean isOperatorOrConsole(ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP)) {
            return true;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return false;
        }
        return server.getConfigurationManager().isPlayerOpped(player.username);
    }

    private static String resolveOnlineOrExactName(String input) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            EntityPlayerMP online = server.getConfigurationManager().getPlayerEntity(input);
            if (online != null) {
                return online.username;
            }
        }
        return input;
    }

    private static boolean isHttpUrl(String value) {
        if (value == null) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    private static void sendHelp(ICommandSender sender, boolean isOp) {
        ServerSkinManager.sendFeedback(sender, EnumChatFormatting.GOLD, "=== Huong dan lenh /skin ===");
        ServerSkinManager.sendFeedback(sender, EnumChatFormatting.AQUA, "/skin <ten> - Doi skin theo ten (Mojang / Ely.by / LittleSkin)");
        ServerSkinManager.sendFeedback(sender, EnumChatFormatting.AQUA, "/skin url <link.png> - Doi skin tu link anh PNG truc tiep");
        ServerSkinManager.sendFeedback(sender, EnumChatFormatting.AQUA, "/skin clear (hoac /skin reset) - Go skin ve Steve mac dinh");
        ServerSkinManager.sendFeedback(sender, EnumChatFormatting.AQUA, "/skin update - Bo qua cache va tai lai skin moi nhat");
        if (isOp) {
            ServerSkinManager.sendFeedback(sender, EnumChatFormatting.YELLOW, "/skin set <nguoi_choi> <ten|url> - [OP] Doi skin cho nguoi khac");
            ServerSkinManager.sendFeedback(sender, EnumChatFormatting.YELLOW, "/skin clear <nguoi_choi> - [OP] Go skin nguoi choi");
            ServerSkinManager.sendFeedback(sender, EnumChatFormatting.YELLOW, "/skin reload - [OP] Tai lai config.json");
        }
    }
}
