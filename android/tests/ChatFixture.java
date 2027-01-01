import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// Creates synthetic test data with no real conversation or personal information.
class ChatFixture {
    public static void main(String[] args) throws Exception {
        BufferedImage img=new BufferedImage(1080,2160,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        boolean dark=args.length>1;
        g.setColor(dark?new Color(0x111111):new Color(0xededed));g.fillRect(0,0,1080,2160);
        g.setColor(dark?Color.WHITE:Color.BLACK);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,42));
        g.drawString("软件工程课程群 (56)",310,115);
        g.setColor(Color.GRAY);g.drawString("19:28",480,310);
        g.drawString("任课教师",160,450);
        g.setColor(dark?new Color(0x333333):Color.WHITE);g.fillRoundRect(145,480,838,455,22,22);
        g.setColor(dark?Color.WHITE:Color.BLACK);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,46));
        String[] lines=dark?new String[]{"【数据结构】请同学们注意","明晚八点前提交实验二报告，","格式为 PDF，上传到学习通。","下周五 16:30 前另交源码。"}:
             new String[]{"【软件工程】","请于2030年1月18日18:00前","提交实验报告，格式为 PDF，","按学号命名，上传到学习通。"};
        if(args.length>1 && args[1].equals("change"))
            lines=new String[]{"【软件工程】","实验报告延期至","2030年1月21日20:00。","提交方式不变。"};
        if(args.length>1 && args[1].equals("batch"))
            lines=new String[]{"【数据结构】","请于明晚八点前提交项目报告，","上传到学习通。","后天 20:30 前另交源码。"};
        for(int i=0;i<lines.length;i++)g.drawString(lines[i],186,562+i*94);
        g.setColor(new Color(0x92e469));g.fillRoundRect(719,1030,187,109,14,14);
        g.setColor(Color.BLACK);g.drawString("收到",761,1103);
        g.dispose();ImageIO.write(img,"png",new File(args[0]));
    }
}
