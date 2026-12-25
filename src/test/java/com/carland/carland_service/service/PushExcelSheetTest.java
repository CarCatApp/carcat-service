package com.carland.carland_service.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PushExcelSheetTest {

    @Test
    void readsPhoneAsTextAndKeepsExtraColumns() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("push");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("telefon");
            header.createCell(1).setCellValue("ad");
            header.createCell(2).setCellValue("marka");
            header.createCell(3).setCellValue("model");
            header.createCell(4).setCellValue("endirim");
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("+994702151506");
            row.createCell(1).setCellValue("Aslan Ehmedov");
            row.createCell(2).setCellValue("Kia");
            row.createCell(3).setCellValue("Sorento");
            row.createCell(4).setCellValue("5%");
            workbook.write(out);
            bytes = out.toByteArray();
        }

        PushExcelSheet.Parsed parsed = PushExcelSheet.parse(new ByteArrayInputStream(bytes));
        assertEquals(List.of("telefon", "ad", "marka", "model", "endirim"), parsed.columns());
        assertEquals(1, parsed.rows().size());
        Map<String, String> first = parsed.rows().get(0);
        assertEquals("+994702151506", first.get("telefon"));
        assertEquals("Aslan Ehmedov", first.get("ad"));
        assertEquals("5%", first.get("endirim"));
    }

    @Test
    void readsNumericPhoneAndSkipsDuplicate() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("push");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Phone");
            header.createCell(1).setCellValue("Name");
            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue(994702151506d);
            first.createCell(1).setCellValue("Aslan");
            Row second = sheet.createRow(2);
            second.createCell(0).setCellValue("+994702151506");
            second.createCell(1).setCellValue("Other");
            workbook.write(out);
            bytes = out.toByteArray();
        }

        PushExcelSheet.Parsed parsed = PushExcelSheet.parse(new ByteArrayInputStream(bytes));
        assertEquals(1, parsed.rows().size());
        assertEquals(1, parsed.duplicatePhoneCount());
        assertEquals("+994702151506", parsed.rows().get(0).get("telefon"));
        assertEquals("Aslan", parsed.rows().get(0).get("ad"));
    }

    @Test
    void exportRoundTripKeepsPhoneText() {
        byte[] bytes = PushExcelSheet.write(List.of(
                new PushExcelSheet.ExportRow(12L, "+994702151506", "Aslan", "Ehmedov", "Kia", "Sorento")
        ));
        PushExcelSheet.Parsed parsed = PushExcelSheet.parse(new ByteArrayInputStream(bytes));
        assertEquals("+994702151506", parsed.rows().get(0).get("telefon"));
        assertEquals("Aslan", parsed.rows().get(0).get("ad"));
        assertEquals("Kia", parsed.rows().get(0).get("marka"));
    }

    @Test
    void rejectsSheetWithoutPhoneColumn() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("push");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("ad");
            workbook.write(out);
            bytes = out.toByteArray();
        }
        assertThrows(RuntimeException.class, () -> PushExcelSheet.parse(new ByteArrayInputStream(bytes)));
    }

    @Test
    void rejectsPhoneWhenItIsNotTheFirstColumn() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("push");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("ad");
            header.createCell(1).setCellValue("telefon");
            workbook.write(out);
            bytes = out.toByteArray();
        }
        assertThrows(RuntimeException.class, () -> PushExcelSheet.parse(new ByteArrayInputStream(bytes)));
    }

    @Test
    void joinsColumnsAfterPhoneInOrder() {
        Map<String, String> row = new java.util.LinkedHashMap<>();
        row.put("telefon", "+994702151506");
        row.put("ad", "Hörmətli Aslan Ehmedov,");
        row.put("marka", "Kia Sorento üçün");
        row.put("booking", "növbə ala bilərsiniz");
        assertEquals(
                "Hörmətli Aslan Ehmedov, Kia Sorento üçün növbə ala bilərsiniz",
                PushExcelSheet.joinAfterPhone(row)
        );
    }
}
