package com.salomon.intranet.guides;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import java.io.*;
import java.util.*;

final class RemissionGuidePdf {
    private final PDPageContentStream out;
    private final PDType1Font normal=new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDType1Font bold=new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final float H=PDRectangle.A4.getHeight();
    private RemissionGuidePdf(PDPageContentStream out){this.out=out;}
    private String clean(String value)throws IOException{
        String s=Objects.toString(value,"").replaceAll("[\\r\\n\\t]+"," ");
        StringBuilder safe=new StringBuilder();
        for(int i=0;i<s.length();i++){
            String ch=String.valueOf(s.charAt(i));
            try{normal.getStringWidth(ch);safe.append(ch);}catch(IllegalArgumentException ex){safe.append('?');}
        }
        return safe.toString();
    }
    private void text(float x,float y,float size,boolean heavy,String value)throws IOException{
        out.beginText();out.setFont(heavy?bold:normal,size);out.newLineAtOffset(x,H-y);out.showText(clean(value));out.endText();
    }
    private List<String> lines(String s,float width,float size)throws IOException{
        List<String> lines=new ArrayList<>();
        StringBuilder line=new StringBuilder();
        for(int i=0;i<s.length();i++){
            char ch=s.charAt(i);
            if(line.length()>0&&normal.getStringWidth(line.toString()+ch)*size/1000>width){
                lines.add(line.toString());line.setLength(0);
            }
            line.append(ch);
        }
        if(line.length()>0)lines.add(line.toString());
        return lines;
    }
    private void wrapped(float x,float y,float width,float size,String value,int maxLines)throws IOException{
        String s=clean(value);List<String> lines=lines(s,width,size);
        while(lines.size()>maxLines&&size>2f){size-=0.25f;lines=lines(s,width,size);}
        for(String line:lines){text(x,y,size,false,line);y+=size+2;}
    }
    private void box(float x,float top,float w,float h)throws IOException{out.addRect(x,H-top-h,w,h);out.stroke();}
    private void bar(float x,float top,float w,String label)throws IOException{
        out.setNonStrokingColor(0f);out.addRect(x,H-top-16,w,16);out.fill();
        out.setNonStrokingColor(1f);text(x+5,top+11,9,true,label);out.setNonStrokingColor(0f);
    }
    private void section(float x,float top,float w,float h,String title,String... lines)throws IOException{
        box(x,top,w,h);bar(x,top,w,title);
        float y=top+27;
        for(String line:lines){wrapped(x+5,y,w-10,8,line,2);y+=24;}
    }
    private static String val(Map<String,String> f,String key){return f.getOrDefault(key,"");}
    static byte[] render(RemissionGuideController.Guide guide)throws IOException{
        try(PDDocument doc=new PDDocument();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            var f=guide.data().fields();var items=guide.data().items();int total=(items.size()+7)/8;
            for(int page=0;page<total;page++){
                PDPage p=new PDPage(PDRectangle.A4);doc.addPage(p);
                try(PDPageContentStream stream=new PDPageContentStream(doc,p)){
                    new RemissionGuidePdf(stream).draw(guide,f,items,page,total);
                }
            }
            doc.save(bytes);return bytes.toByteArray();
        }
    }
    private void draw(RemissionGuideController.Guide g,Map<String,String> f,List<Map<String,String>> items,int page,int total)throws IOException{
        var company=GuideCompany.current();
        text(26,40,23,true,"SALOMON");
        wrapped(26,55,267,10,company.name(),1);
        wrapped(26,69,267,8,company.address(),1);
        wrapped(26,80,267,8,company.phone(),1);
        wrapped(26,91,267,8,company.email(),1);
        box(306,24,263,75);text(317,40,13,true,"R.U.C. "+(company.ruc().isBlank()?"No configurado":company.ruc()));
        bar(306,45,263,"GUIA DE REMISION - TRANSPORTISTA");
        text(317,75,14,true,g.number());wrapped(317,90,245,9,"REGISTRO MTC "+(company.mtc().isBlank()?"No configurado":company.mtc()),1);
        text(26,115,10,true,"DOCUMENTO INTERNO - NO AUTORIZADO POR SUNAT");
        text(26,132,9,false,"Fecha de emisión: "+val(f,"issueDate")+"        Inicio del traslado: "+val(f,"transferDate"));
        section(26,142,269,78,"PUNTO DE PARTIDA","Dirección: "+val(f,"originAddress"),"Distrito: "+val(f,"originDistrict")+" / Prov.: "+val(f,"originProvince")+" / Dep.: "+val(f,"originDepartment"));
        section(300,142,269,78,"PUNTO DE LLEGADA","Dirección: "+val(f,"destinationAddress"),"Distrito: "+val(f,"destinationDistrict")+" / Prov.: "+val(f,"destinationProvince")+" / Dep.: "+val(f,"destinationDepartment"));
        section(26,226,269,66,"REMITENTE",val(f,"senderName"),"RUC: "+val(f,"senderRuc")+"  DNI: "+val(f,"senderDni"));
        section(300,226,269,66,"DESTINATARIO",val(f,"recipientName"),"RUC: "+val(f,"recipientRuc")+"  DNI: "+val(f,"recipientDni"));
        float[] xs={26,292,348,412,477,569};
        String[] labels={"DESCRIPCION","U. MEDIDA","CANTIDAD","PESO","COSTO MINIMO"};
        String[] keys={"description","unit","quantity","weight","cost"};
        for(int c=0;c<5;c++)bar(xs[c],300,xs[c+1]-xs[c],labels[c]);
        for(int row=0;row<8;row++){
            int index=page*8+row;float y=316+row*34;
            for(int c=0;c<5;c++){
                box(xs[c],y,xs[c+1]-xs[c],34);
                if(index<items.size())wrapped(xs[c]+4,y+10,xs[c+1]-xs[c]-8,8,val(items.get(index),keys[c]),3);
            }
        }
        section(26,595,180,100,"UNIDAD Y CONDUCTOR","Marca: "+val(f,"vehicleBrand")+" / Placa: "+val(f,"plate"),"Certificado: "+val(f,"certificate"),"Conductor: "+val(f,"driverName")+" / Lic.: "+val(f,"driverLicense"));
        section(211,595,176,100,"SUBCONTRATACION","Subcontratado: "+("true".equals(val(f,"subcontracted"))?"Sí":"No"),"RUC: "+val(f,"subcontractRuc"),val(f,"subcontractName"));
        section(392,595,177,100,"EMPRESA QUE PAGA","RUC: "+val(f,"payerRuc"),"Documento: "+val(f,"payerDocument"),val(f,"payerName"));
        box(26,701,543,45);text(32,713,9,true,"OBSERVACIONES");wrapped(32,725,530,8,val(f,"observations"),2);
        box(26,752,543,43);text(32,764,9,true,"CONFORMIDAD DEL CLIENTE");wrapped(32,777,320,8,"Sr.(a): "+val(f,"clientName"),2);text(390,780,9,false,"Firma: __________________");
        text(26,813,8,false,"Registro interno por: "+g.createdBy()+" | Página "+(page+1)+" de "+total);
    }
}
