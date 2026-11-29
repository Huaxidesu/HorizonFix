package dev.dsmnh.horizon.fix.opis;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import net.minecraft.launchwrapper.Launch;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import dev.dsmnh.horizon.fix.FixConfig;

/**
 * 在 Opis 的类装载之后才挂接采集适配。
 *
 * <p>Opis 是可选模组，且适配点位于它自己的类上，因此使用晚期 Mixin 配置：只有确认 Opis 已安装、
 * 且队列中存在受支持的产物时才登记。预检按模组容器的原始 jar 计算指纹，不读取任何 Opis 类，
 * 避免在装载阶段提前触发目标类初始化。</p>
 */
@LateMixin
public class OpisLateMixinLoader implements ILateMixinLoader {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    /** 已验证的产物：镜像中 Opis 1.4.12-mapless 的 SHA-256。 */
    private static final String VERIFIED_SHA256 = "50db7e9b67813511f5c1103d251ef3bdcd87dc41158eddf765a253b84bdc6cb1";

    @Override
    public String getMixinConfig() {
        return "mixins.horizonfix.opis.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        if (loadedMods == null || !loadedMods.contains("Opis")) {
            LOG.info("[HorizonFix] 未安装 Opis，采集适配未启用");
            return Collections.emptyList();
        }
        try {
            loadConfig();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 晚期阶段读取配置失败，使用默认值", t);
        }
        if (!FixConfig.opisBroadcastEnabled && !FixConfig.opisOnDemandEnabled) {
            LOG.info("[HorizonFix] Opis 播报与按需采集均已关闭，适配未启用");
            return Collections.emptyList();
        }

        String fingerprint = fingerprint();
        if (fingerprint == null) {
            LOG.info("[HorizonFix] 未能读取 Opis 产物指纹，采集适配未启用");
            return Collections.emptyList();
        }
        if (!VERIFIED_SHA256.equalsIgnoreCase(fingerprint)) {
            LOG.info("[HorizonFix] Opis 产物指纹不受支持（{}），采集适配未启用，Opis 维持原有行为", fingerprint);
            return Collections.emptyList();
        }

        List<String> mixins = new ArrayList<String>(3);
        mixins.add("MixinOpisServerTickHandler");
        mixins.add("MixinOpisServerMessageHandler");
        mixins.add("MixinOpisCommandStart");
        LOG.info("[HorizonFix] Opis 采集适配已启用：{}", mixins);
        return mixins;
    }

    /** 在 Mixin 阶段单独读取配置：此时 mod 的 preInit 尚未执行。 */
    private static void loadConfig() {
        File home = Launch.minecraftHome;
        File base = home != null ? home : new File(".");
        FixConfig.load(new File(new File(base, "config"), "HorizonFix.cfg"));
    }

    private static String fingerprint() {
        File jar = findOpisJar();
        if (jar == null) return null;
        InputStream in = null;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            in = new FileInputStream(jar);
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            StringBuilder builder = new StringBuilder();
            for (byte b : digest.digest()) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 计算 Opis 产物指纹失败: {}", t.toString());
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                    // 关闭失败不影响指纹结果。
                }
            }
        }
    }

    private static File findOpisJar() {
        File home = Launch.minecraftHome;
        File[] candidates = { new File(new File(home != null ? home : new File("."), "mods"), ""),
                new File("mods"), new File(".") };
        for (File dir : candidates) {
            File found = scan(dir);
            if (found != null) return found;
        }
        return null;
    }

    private static File scan(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File file : files) {
            if (!file.isFile()) continue;
            String name = file.getName().toLowerCase();
            if (name.startsWith("opis-") && name.endsWith(".jar")) return file;
        }
        return null;
    }
}
