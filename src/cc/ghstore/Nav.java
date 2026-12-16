package cc.ghstore;

/** 页面切换方向 + 下一个页面内容进入方向（dock 常驻，只有页面内容平移）。 */
public class Nav {
    /** true：前进（目标序号大于当前）；false：后退。 */
    public static boolean enterForward = true;
    /** +1：内容从右侧进入；-1：从左侧进入；0：不做进入动画。 */
    public static int pendingEnterDir = 0;
}
