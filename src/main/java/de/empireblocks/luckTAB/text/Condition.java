/*
 * LuckTAB - LuckPerms-based tablist and sidebar plugin
 * Copyright (C) 2026  LucasTHCR
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package de.empireblocks.luckTAB.text;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;

// Eine Bedingung wie "%player_level% >= 10". Ohne Operator zaehlt, ob der Wert "ja" bedeutet.
public final class Condition {

    private static final Pattern COMPARISON = Pattern.compile("^(.*?)\\s+(>=|<=|!=|==|=|>|<)(?:\\s+(.*))?$");
    private static final Pattern GROUPED = Pattern.compile("-?\\d{1,3}(,\\d{3})+(\\.\\d+)?");

    private Condition() {
    }

    public static boolean test(String condition, UnaryOperator<String> resolver) {
        Matcher matcher = COMPARISON.matcher(condition);
        if (!matcher.matches()) {
            String value = plain(resolver.apply(condition)).toLowerCase(Locale.ROOT);
            return !(value.isEmpty() || value.equals("0") || value.equals("no")
                    || value.equals("false") || value.equals("null"));
        }

        String left = plain(resolver.apply(matcher.group(1)));
        String right = matcher.group(3) == null ? "" : plain(resolver.apply(matcher.group(3)));
        String operator = matcher.group(2);
        BigDecimal leftNumber = number(left);
        BigDecimal rightNumber = number(right);
        boolean numeric = leftNumber != null && rightNumber != null;

        boolean equal = numeric ? leftNumber.compareTo(rightNumber) == 0 : left.equalsIgnoreCase(right);
        return switch (operator) {
            case "=", "==" -> equal;
            case "!=" -> !equal;
            case ">" -> numeric && leftNumber.compareTo(rightNumber) > 0;
            case ">=" -> numeric && leftNumber.compareTo(rightNumber) >= 0;
            case "<" -> numeric && leftNumber.compareTo(rightNumber) < 0;
            default -> numeric && leftNumber.compareTo(rightNumber) <= 0;
        };
    }

    public static String plain(String text) {
        if (text == null) {
            return "";
        }
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', text)).trim();
    }

    // null, wenn der Text keine Zahl ist
    public static BigDecimal number(String text) {
        String value = GROUPED.matcher(text).matches() ? text.replace(",", "") : text;
        if (value.length() > 40 || value.indexOf('e') >= 0 || value.indexOf('E') >= 0) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
