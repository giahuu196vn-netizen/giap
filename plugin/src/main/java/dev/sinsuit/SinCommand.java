package dev.sinsuit;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class SinCommand implements CommandExecutor {
    private final HenshinManager henshinManager;
    private final SkillService skillService;

    public SinCommand(HenshinManager henshinManager, SkillService skillService) {
        this.henshinManager = henshinManager;
        this.skillService = skillService;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Chỉ người chơi mới dùng được lệnh này.");
            return true;
        }
        if (args.length == 0) {
            player.sendMessage("§6/sin henshin <pride|wrath|greed|envy|lust|gluttony|sloth>");
            player.sendMessage("§6/sin unhenshin | /sin skill | /sin debug | /sin buff <dmgMult> <defMult>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "henshin" -> {
                if (args.length < 2) {
                    player.sendMessage("§cThiếu tên Đại Tội.");
                    return true;
                }
                Sin sin = Sin.fromId(args[1]);
                if (sin == null) {
                    player.sendMessage("§cChỉ hỗ trợ 7 Đại Tội (không có void).");
                    return true;
                }
                henshinManager.startHenshin(player, sin);
            }
            case "unhenshin", "cancel" -> henshinManager.cancelOrUnhénshin(player, true);
            case "skill" -> skillService.activateSinSkill(player);
            case "buff" -> {
                if (args.length < 3) {
                    player.sendMessage("§cDùng: /sin buff <he_so_sat_thuong> <he_so_giap>");
                    return true;
                }
                try {
                    double dmg = Double.parseDouble(args[1]);
                    double def = Double.parseDouble(args[2]);
                    SuitState st = henshinManager.getState(player);
                    st.setBonusDamageMultiplier(dmg);
                    st.setBonusDefenseMultiplier(def);
                    player.sendMessage("§aĐã buff: DMG x" + dmg + ", DEF x" + def);
                } catch (NumberFormatException ex) {
                    player.sendMessage("§cHệ số phải là số hợp lệ.");
                }
            }
            case "debug" -> {
                SuitState st = henshinManager.getState(player);
                player.sendMessage("§e[SinSuit Debug] ActiveSin=" + st.getActiveSin()
                        + ", Henshin=" + st.isHenshinActive()
                        + ", Transforming=" + st.isTransforming()
                        + ", HasSavedBelt=" + (st.getSavedBelt() != null)
                        + ", BeltSlot=" + st.getSavedBeltSlot()
                        + ", Wrath=" + st.getWrathStacks()
                        + ", DmgMult=" + st.getBonusDamageMultiplier()
                        + ", DefMult=" + st.getBonusDefenseMultiplier());
            }
            default -> player.sendMessage("§cLệnh con không tồn tại.");
        }
        return true;
    }
}
