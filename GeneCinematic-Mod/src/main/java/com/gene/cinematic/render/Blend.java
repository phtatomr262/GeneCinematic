package com.gene.cinematic.render;

/** 绘制方式（也是绘制顺序）：先实心（写深度），再半透明，最后叠加发光。 */
public enum Blend {
    /** 实心物体（废铁块），写深度，不混合。 */
    SOLID,
    /** 普通透明（烟、焦痕、灰尘、预警圈），不写深度。 */
    ALPHA,
    /** 叠加发光（光束、火花、光环），不写深度。 */
    ADD
}
