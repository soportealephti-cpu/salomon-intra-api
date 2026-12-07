package com.salomon.intranet.guides;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RemissionGuidePdfTest {
    @Test
    void rendersDownloadWithAllItemsAndInternalStatus() throws Exception {
        var items=new ArrayList<Map<String,String>>();
        for(int i=1;i<=9;i++)items.add(Map.of("description","Equipo "+i,"unit","UND","quantity","1","weight","2","cost","3"));
        var input=new RemissionGuideController.GuideInput(UUID.randomUUID(),Map.of("issueDate","2026-12-07","transferDate","2026-12-08","senderName","Compañía de prueba","recipientName","Cliente de prueba","plate","ABC-123"),items);
        var guide=new RemissionGuideController.Guide(1,"INT-000001","2026-12-07","recepcion",input);
        byte[] bytes=RemissionGuidePdf.render(guide);
        try(var doc=Loader.loadPDF(bytes)){
            assertEquals(2,doc.getNumberOfPages());
            var text=new PDFTextStripper().getText(doc);
            assertTrue(text.contains("INT-000001"));
            assertTrue(text.contains("SALOMON"));
            assertFalse(text.contains("20507237984"));
            assertFalse(text.contains("1507447MRP"));
            assertTrue(text.contains("NO AUTORIZADO POR SUNAT"));
            assertTrue(text.contains("Compañía de prueba"));
            assertTrue(text.contains("Equipo 9"));
        }
    }
}
