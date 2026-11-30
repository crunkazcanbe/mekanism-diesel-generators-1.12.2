package com.jambonbeurre78.mdg.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.MDG;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * One sound event per entry of sounds.json (engine start / shutdown / ramps / a loop per throttle notch, fuel machines).
 * Modified for the 1.12.2 port: registered straight from sounds.json; based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class ModSounds {
    private static final Map<String, SoundEvent> BY_NAME = new HashMap<>();

    private ModSounds() {}

    @Nullable
    public static SoundEvent get(String name) { return BY_NAME.get(name); }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<SoundEvent> e) {
        String path = "/assets/" + MDG.MODID + "/sounds.json";
        try (InputStream in = ModSounds.class.getResourceAsStream(path)) {
            JsonObject json = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, com.google.gson.JsonElement> en : json.entrySet()) {
                String name = en.getKey();
                ResourceLocation id = new ResourceLocation(MDG.MODID, name);
                SoundEvent ev = new SoundEvent(id).setRegistryName(id);
                e.getRegistry().register(ev);
                BY_NAME.put(name, ev);
            }
        } catch (Exception ex) {
            MDG.LOG.error("cannot read {}", path, ex);
        }
    }
}
