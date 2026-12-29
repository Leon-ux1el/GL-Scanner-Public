package com.gl.scanner;
import java.util.*;
public final class CtcDecoder {
    public static final class Text {public final String value;public final double confidence;Text(String v,double c){value=v;confidence=c;}}
    private CtcDecoder(){}
    private static final class Prefix {double blank=Double.NEGATIVE_INFINITY,ink=Double.NEGATIVE_INFINITY;int last;Prefix(int last){this.last=last;}double total(){return add(blank,ink);}}
    private static double add(double a,double b){if(a==Double.NEGATIVE_INFINITY)return b;if(b==Double.NEGATIVE_INFINITY)return a;double max=Math.max(a,b);return max+Math.log(Math.exp(a-max)+Math.exp(b-max));}
    /** Prefix CTC combines alternate alignments; it has no spelling dictionary or language rewriting. */
    public static Text beam(float[][] probabilities,List<String> alphabet){
        if(probabilities.length==0)return new Text("",0);Map<String,Prefix> beam=new HashMap<>();Prefix start=new Prefix(0);start.blank=0;beam.put("",start);
        for(float[] row:probabilities){if(row.length!=alphabet.size())throw new IllegalArgumentException("Словарь не соответствует модели распознавания");double sum=0;boolean probability=true;for(float v:row){sum+=v;if(v<0||v>1)probability=false;}probability&=Math.abs(sum-1)<.02;
            double max=-Double.MAX_VALUE;if(!probability)for(float v:row)max=Math.max(max,v);double denominator=0;if(!probability)for(float v:row)denominator+=Math.exp(v-max);
            double[] log=new double[row.length];for(int i=0;i<row.length;i++)log[i]=probability?Math.log(Math.max(1e-12,row[i])):row[i]-max-Math.log(denominator);
            Set<Integer> candidates=new HashSet<>();candidates.add(0);for(int k=0;k<4;k++){int best=-1;for(int i=1;i<row.length;i++)if(!candidates.contains(i)&&(best<0||log[i]>log[best]))best=i;if(best>=0)candidates.add(best);}
            Map<String,Prefix> next=new HashMap<>();for(Map.Entry<String,Prefix> entry:beam.entrySet()){String text=entry.getKey();Prefix prefix=entry.getValue();Prefix same=next.computeIfAbsent(text,k->new Prefix(prefix.last));same.blank=add(same.blank,prefix.total()+log[0]);Set<Integer> symbols=new HashSet<>(candidates);if(prefix.last>0)symbols.add(prefix.last);
                for(int symbol:symbols)if(symbol>0){if(symbol==prefix.last)same.ink=add(same.ink,prefix.ink+log[symbol]);String extended=text+alphabet.get(symbol);Prefix fresh=next.computeIfAbsent(extended,k->new Prefix(symbol));fresh.ink=add(fresh.ink,(symbol==prefix.last?prefix.blank:prefix.total())+log[symbol]);}}
            ArrayList<Map.Entry<String,Prefix>> sorted=new ArrayList<>(next.entrySet());sorted.sort((a,b)->Double.compare(b.getValue().total(),a.getValue().total()));beam=new LinkedHashMap<>();for(int i=0;i<Math.min(6,sorted.size());i++)beam.put(sorted.get(i).getKey(),sorted.get(i).getValue());
        }
        Map.Entry<String,Prefix> winner=beam.entrySet().iterator().next();Text greedy=decode(probabilities,alphabet);double confidence=greedy.confidence>0?Math.min(.89,greedy.confidence):Math.min(.89,Math.exp(winner.getValue().total()/Math.max(1,winner.getKey().length())));String value=winner.getKey().trim();if(!value.equals(greedy.value))confidence=Math.min(.84,confidence);return new Text(value,confidence);
    }
    public static Text decode(float[][] probabilities,List<String> alphabet){StringBuilder text=new StringBuilder();int previous=-1,count=0;double confidence=0;
        for(float[] row:probabilities){if(row.length!=alphabet.size())throw new IllegalArgumentException("Словарь не соответствует модели распознавания");int best=0;for(int i=1;i<row.length;i++)if(row[i]>row[best])best=i;
            if(best!=0&&best!=previous){text.append(alphabet.get(best));double score=row[best];if(score>1||score<0){double sum=0;for(float value:row)sum+=Math.exp(value-row[best]);score=1/sum;}confidence+=score;count++;}previous=best;
        }return new Text(text.toString().trim(),count==0?0:confidence/count);
    }
}
