import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 生成启动图标：红底白字的「赊」。只在构建前跑一次。 */
public class GenIcon {
    public static void main(String[] args) throws Exception {
        int[] sizes = {48, 72, 96, 144, 192};
        String[] dirs = {"mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi"};
        String base = "E:/projects/credit-book/app/src/main/res/";
        String[] families = {"Microsoft YaHei", "SimHei", "DengXian", "SimSun"};
        String use = null;
        for (String f : families) {
            Font t = new Font(f, Font.BOLD, 20);
            if (t.canDisplay('赊')) { use = f; break; }
        }
        System.out.println("font=" + use);
        for (int i = 0; i < sizes.length; i++) {
            int s = sizes[i];
            BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0xC1, 0x40, 0x2B));
            g.fillRoundRect(0, 0, s, s, (int) (s * 0.24), (int) (s * 0.24));
            g.setColor(new Color(0xFF, 0xFB, 0xF1));
            if (s >= 96) {
                int m = (int) (s * 0.14);
                g.fillRoundRect(m, (int) (s * 0.2), s - 2 * m, (int) (s * 0.035), 6, 6);
            }
            if (use != null) {
                Font font = new Font(use, Font.BOLD, (int) (s * 0.54));
                g.setFont(font);
                FontMetrics fm = g.getFontMetrics();
                String str = "赊";
                int x = (s - fm.stringWidth(str)) / 2;
                int y = (s - fm.getHeight()) / 2 + fm.getAscent() + (int) (s * 0.03);
                g.setColor(Color.WHITE);
                g.drawString(str, x, y);
            } else {
                g.setColor(Color.WHITE);
                g.fillRect((int) (s * 0.3), (int) (s * 0.3), (int) (s * 0.4), (int) (s * 0.4));
            }
            g.dispose();
            File out = new File(base + dirs[i] + "/ic_launcher.png");
            ImageIO.write(img, "png", out);
        }
        System.out.println("icons done");
    }
}
