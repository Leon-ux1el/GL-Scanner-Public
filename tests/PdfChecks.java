import com.gl.scanner.JpegPdf;
import java.awt.*;import java.awt.image.*;import javax.imageio.*;import java.io.*;
public class PdfChecks {
 public static void main(String[] args)throws Exception{
  BufferedImage b=new BufferedImage(600,850,BufferedImage.TYPE_INT_RGB);Graphics2D g=b.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,600,850);g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.BOLD,24));g.drawString("GL Scanner / PDF verification",50,100);g.setColor(new Color(0x16965E));g.fillRect(50,150,500,8);g.setFont(new Font("SansSerif",Font.PLAIN,20));for(int i=0;i<8;i++)g.drawString("Scanned document line "+(i+1),50,230+45*i);g.dispose();ByteArrayOutputStream jpeg=new ByteArrayOutputStream();ImageIO.write(b,"jpeg",jpeg);
  try(JpegPdf pdf=new JpegPdf(new File(args[0]),2)){pdf.add(jpeg.toByteArray(),600,850,595,842,14);pdf.add(jpeg.toByteArray(),600,850,842,595,14);pdf.finish();}
  boolean rejected=false;try(JpegPdf pdf=new JpegPdf(new File(args[0]+".partial"),2)){pdf.add(jpeg.toByteArray(),600,850,595,842,14);pdf.finish();}catch(IOException expected){rejected=true;}if(!rejected)throw new AssertionError("Incomplete PDF accepted");new File(args[0]+".partial").delete();System.out.println("PASS: streaming 2-page PDF generated; incomplete export rejected");
 }
}
