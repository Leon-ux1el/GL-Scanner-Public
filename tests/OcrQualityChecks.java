import com.gl.scanner.*;import java.io.*;import java.awt.*;import java.awt.image.*;import javax.imageio.*;
public class OcrQualityChecks {
 static int distance(String a,String b){int[] row=new int[b.length()+1];for(int j=0;j<row.length;j++)row[j]=j;for(int i=1;i<=a.length();i++){int old=row[0];row[0]=i;for(int j=1;j<=b.length();j++){int previous=row[j];row[j]=Math.min(Math.min(row[j]+1,row[j-1]+1),old+(a.charAt(i-1)==b.charAt(j-1)?0:1));old=previous;}}return row[b.length()];}
 static String normalized(String text){return text.replaceAll("\\s+"," ").trim().toLowerCase(java.util.Locale.ROOT);}
 public static void main(String[] args)throws Exception{
  nu.pattern.OpenCV.loadLocally();File models=new File(args[0]),directory=new File(args[1]);directory.mkdirs();
  String[] expected={"Проверка качества распознавания документов","Сохранить исходный скан и печатный текст","Номер документа 1234567890","Дата выдачи 06.11.2026"};int sum=0,total=0;
  try(OcrEngine engine=new OcrEngine(new File(models,"text_detector.onnx"),new File(models,"ru_handwriting.onnx"),new File(models,"ru_keys.txt"))){
   for(int fixture=0;fixture<3;fixture++){BufferedImage image=new BufferedImage(2400,3200,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,2400,3200);g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);g.setFont(new Font("SansSerif",Font.PLAIN,fixture==0?42:24));g.setColor(fixture==2?new Color(175,175,175):Color.BLACK);for(int i=0;i<expected.length;i++)g.drawString(expected[i],160,360+i*190);g.dispose();File file=new File(directory,"quality-"+fixture+".png");ImageIO.write(image,"png",file);OcrEngine.Result result=engine.recognize(file,null,()->false);String reference=normalized(String.join(" ",expected)),actual=normalized(result.text);int errors=distance(reference,actual);sum+=errors;total+=reference.length();System.out.println("fixture "+fixture+" errors="+errors+"/"+reference.length()+" text="+actual);}
  }
  System.out.println("TOTAL_CER "+sum+"/"+total);
 }
}
