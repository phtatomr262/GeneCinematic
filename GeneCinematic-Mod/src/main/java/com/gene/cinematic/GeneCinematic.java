package com.gene.cinematic;

import com.gene.cinematic.client.ClientBootstrap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * GeneCinematic —— 副本大场景演出 MOD。
 *
 * 服务器管逻辑（时间轴、伤害、唤醒 BOSS、轰炸落点），本 MOD 只管「看起来怎样」。
 * 所有世界内效果都由 32x32 像素贴图的粒子 / 面片组成（textures/particle、beam、decal、model）。
 *
 * 兼容性原则（ArcartX 2.16.1953 及之后版本）：
 *   - 独立网络通道 gene:cinematic，不碰 arcartx:main；
 *   - 不用 Mixin，不调用 / 反射 ArcartX 的任何类；
 *   - 不替换原版后处理链（GameRenderer#postEffect，ArcartX 的 shader 包会用它），后处理用自己的帧缓冲；
 *   - 镜头只在 Forge 的 ViewportEvent 上做「叠加」偏移，ArcartX 镜头场景期间照样生效、不抢控制；
 *   - 跟随实体只用原版实体网络 ID（服务器在事件里发），不读取 ArcartX 模型。
 *
 * 渲染 MOD 兼容（Embeddium / Aperture / Oculus）：
 *   - 世界效果用自己的着色器 gcine_fx，不被按名字改写原版着色器的渲染 MOD 二次处理；
 *   - 画之前把帧缓冲读写目标切到颜色附件 0，画完恢复（Aperture 会给主帧缓冲挂额外附件）；
 *   - 装了 Aperture 时，发光效果通过它公开的 ApertureBloomApi 接入泛光（反射调用，不是硬依赖）。
 */
@Mod(GeneCinematic.MODID)
public final class GeneCinematic {

    public static final String MODID = "gene_cinematic";
    public static final String VERSION = "1.0.3";
    public static final Logger LOG = LoggerFactory.getLogger("GeneCinematic");

    public GeneCinematic() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            LOG.info("GeneCinematic 是纯客户端 MOD，服务端不加载任何内容。");
            return;
        }
        ClientBootstrap.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
