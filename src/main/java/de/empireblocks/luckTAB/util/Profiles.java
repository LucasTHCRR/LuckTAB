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

package de.empireblocks.luckTAB.util;

import java.lang.reflect.Method;
import java.util.UUID;

import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import org.bukkit.entity.Player;

// Spielerprofile fuer Tab-Zeilen. Ab 1.21.9 ist GameProfile ein Record, daran scheitern die Getter
// von ProtocolLib. Deshalb geht der Zugriff hier direkt auf die Klassen von Mojang.
public final class Profiles {

    private Profiles() {
    }

    public static PlayerInfoData row(UUID id, String name, String skin, String signature, int ping, String display) {
        return new PlayerInfoData(id, ping, true, EnumWrappers.NativeGameMode.SURVIVAL,
                WrappedGameProfile.fromHandle(profile(id, name, skin, signature)),
                WrappedChatComponent.fromLegacyText(display));
    }

    // Wert und Signatur, beide leer wenn der Spieler keinen Skin hat
    public static String[] skinOf(Player player) throws ReflectiveOperationException {
        Object profile = WrappedGameProfile.fromPlayer(player).getHandle();
        Object properties = call(profile, "properties", "getProperties");
        for (Object property : ((Multimap<?, ?>) properties).values()) {
            if ("textures".equals(call(property, "name", "getName"))) {
                Object signature = call(property, "signature", "getSignature");
                return new String[] {(String) call(property, "value", "getValue"),
                        signature == null ? "" : (String) signature};
            }
        }
        return new String[] {"", ""};
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object profile(UUID id, String name, String skin, String signature) {
        try {
            Class<?> type = Class.forName("com.mojang.authlib.GameProfile");
            Object plain = type.getConstructor(UUID.class, String.class).newInstance(id, name);
            if (skin.isEmpty()) {
                return plain;
            }
            Object property = Class.forName("com.mojang.authlib.properties.Property")
                    .getConstructor(String.class, String.class, String.class)
                    .newInstance("textures", skin, signature.isEmpty() ? null : signature);
            Class<?> map = Class.forName("com.mojang.authlib.properties.PropertyMap");
            if (!type.isRecord()) {
                ((Multimap) call(plain, "getProperties")).put("textures", property);
                return plain;
            }
            Multimap values = HashMultimap.create();
            values.put("textures", property);
            return type.getConstructor(UUID.class, String.class, map)
                    .newInstance(id, name, map.getConstructor(Multimap.class).newInstance(values));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not build a tab list profile", exception);
        }
    }

    private static Object call(Object target, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            try {
                Method method = target.getClass().getMethod(name);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) {
                // anderer Name in einer anderen Version
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + names[0]);
    }
}
