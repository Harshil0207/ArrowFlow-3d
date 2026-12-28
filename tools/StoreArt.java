import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** Vector masters for the ArrowFlow mark and store campaign. Render from project root. */
class StoreArt {
    static final File dir=new File("play/en-US/graphics");
    static final Color blue=new Color(0x214dda), mint=new Color(0x66f4ce);
    static Graphics2D paint(BufferedImage img) {
        var g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }
    static void mark(Graphics2D canvas, double centerX, double centerY, double scale) {
        var g=(Graphics2D)canvas.create();
        g.translate(centerX,centerY);
        g.scale(scale,scale);
        g.translate(-52,-51);
        Path2D p=new Path2D.Double();
        p.moveTo(29,59); p.lineTo(40,59); p.lineTo(40,45); p.quadTo(40,33,52,33);
        p.lineTo(62,33); p.lineTo(62,24); p.lineTo(82,40); p.lineTo(62,56);
        p.lineTo(62,47); p.lineTo(54,47); p.lineTo(54,61); p.quadTo(54,73,42,73);
        p.lineTo(29,73); p.quadTo(22,73,22,66); p.quadTo(22,59,29,59);
        g.translate(0,4);g.setColor(new Color(0x132fa0));g.fill(p);
        g.translate(0,-4);g.setColor(Color.WHITE);g.fill(p);
        g.setColor(mint);g.fillOval(64,61,14,14);g.dispose();
    }
    static void arrow(Graphics2D g, Color c, int... xy) {
        int n=xy.length, x=xy[n-2],y=xy[n-1];
        var route=new Path2D.Double();
        route.moveTo(xy[0],xy[1]);
        for(int i=2;i<n;i+=2) route.lineTo(xy[i],xy[i+1]);
        var shape=new Area(new BasicStroke(26,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND).createStrokedShape(route));
        var t=AffineTransform.getTranslateInstance(x,y);
        t.rotate(Math.atan2(y-xy[n-3],x-xy[n-4]));
        shape.add(new Area(t.createTransformedShape(new Polygon(new int[]{-5,34,-5},new int[]{-30,0,30},3))));
        g.translate(0,9);g.setColor(new Color(0x112c98));g.fill(shape);
        g.translate(0,-4);g.setColor(c.darker());g.fill(shape);
        g.translate(0,-5);g.setPaint(new GradientPaint(0,80,c.brighter(),0,440,c));g.fill(shape);
    }
    static void feature(String file,int width,int height) throws Exception {
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        var g=paint(image);
        g.scale(width/1024.,width/1024.);
        g.translate(0,(height*1024./width-500)/2);
        g.setPaint(new GradientPaint(0,0,new Color(0x1836a9),980,510,new Color(0x335af3)));
        g.fillRect(0,-100,1024,700);
        g.setColor(new Color(255,255,255,40));
        for(int x=16;x<1024;x+=32) for(int y=-48;y<600;y+=32) g.fillOval(x,y,3,3);
        g.setColor(new Color(0x1b3db6));
        g.fillRoundRect(56,116,505,258,76,76);
        g.setFont(new Font("Segoe UI Black",Font.PLAIN,82));
        g.setColor(Color.WHITE);
        g.drawString("ArrowFlow",88,229);
        g.setColor(mint);g.drawString("3D",88,317);
        g.setColor(new Color(0x759bff));g.setStroke(new BasicStroke(4));
        g.drawLine(226,292,493,292);g.fillOval(489,285,14,14);
        var puzzle=(Graphics2D)g.create();
        puzzle.rotate(-.115,763,252);
        arrow(puzzle,Color.WHITE,592,230,592,104,760,104);
        arrow(puzzle,mint,663,230,663,174,851,174,851,97);
        arrow(puzzle,new Color(0xff805b),736,230,905,230,905,341);
        arrow(puzzle,Color.WHITE,595,390,595,296,815,296,815,391,736,391);
        puzzle.setColor(mint);puzzle.fillOval(646,371,32,32);
        puzzle.dispose();g.dispose();
        ImageIO.write(image,"png",new File(dir,file));
    }
    public static void main(String[] args)throws Exception {
        dir.mkdirs();
        var icon=new BufferedImage(512,512,BufferedImage.TYPE_INT_ARGB);
        var g=paint(icon);g.setColor(blue);g.fillRect(0,0,512,512);
        mark(g,256,256,6.1);g.dispose();
        ImageIO.write(icon,"png",new File(dir,"icon.png"));
        feature("featureGraphic.png",1024,500);
        feature("promo-1600x900.png",1600,900);
    }
}
