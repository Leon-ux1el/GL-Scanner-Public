import com.gl.scanner.*;import org.opencv.core.*;import org.opencv.imgcodecs.*;import java.io.*;import java.awt.*;import java.awt.image.*;import javax.imageio.*;import java.util.*;
public final class OcrChecks {
 static int checks;static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{nu.pattern.OpenCV.loadLocally();File models=new File(args[0]);File sample=new File(args[1]),out=new File(args[2]);out.mkdirs();
  try(OcrEngine engine=new OcrEngine(new File(models,"text_detector.onnx"),new File(models,"ru_handwriting.onnx"),new File(models,"ru_keys.txt"))){
   Mat line=Imgcodecs.imread(sample.getPath());CtcDecoder.Text single=engine.readLine(line);line.release();System.out.println("HANDWRITTEN: "+single.value+" score="+single.confidence);check(single.value.equals("Мир меняется быстро"),"Russian handwriting line");
   BufferedImage page=new BufferedImage(1600,2200,BufferedImage.TYPE_INT_RGB);Graphics2D g=page.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,1600,2200);BufferedImage hand=ImageIO.read(sample);for(int y:new int[]{160,570,980})g.drawImage(hand,160,y,1280,174,null);g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.PLAIN,42));g.drawString("Это печатный текст на русском языке.",160,1630);g.drawString("Документ 12345.",160,1750);g.dispose();File combined=new File(out,"mixed-page.png");ImageIO.write(page,"png",combined);
   OcrEngine.Result result=engine.recognize(combined,(n,total)->{},()->false);System.out.println("FULL PAGE:\n"+result.text);check(result.text.split("Мир меняется быстро",-1).length-1==3,"full-page detector reads three handwriting lines");check(result.text.toLowerCase(Locale.ROOT).contains("печатный текст"),"printed Cyrillic in same page");check(result.text.contains("12345"),"digits preserved");check(result.lines>=5,"reading order/line count");
   Mat blank=new Mat(1200,900,CvType.CV_8UC3,Scalar.all(255));File noText=new File(out,"blank.png");Imgcodecs.imwrite(noText.getPath(),blank);blank.release();check(engine.recognize(noText,null,()->false).text.isEmpty(),"blank page produces no invented text");
   boolean cancelled=false;try{engine.recognize(combined,null,()->true);}catch(InterruptedIOException expected){cancelled=true;}check(cancelled,"cancel before inference");
  }
  java.util.List<String> alphabet=Arrays.asList("","а","б"," ");float[][] p={{0,1,0,0},{0,1,0,0},{1,0,0,0},{0,1,0,0},{0,0,0,1},{0,0,1,0}};check(CtcDecoder.decode(p,alphabet).value.equals("аа б"),"CTC duplicate/blank/space handling");System.out.println("PASS: "+checks+" actual OCR and decoder checks");
 }
}
