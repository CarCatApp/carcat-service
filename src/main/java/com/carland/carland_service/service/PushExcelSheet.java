package com.carland.carland_service.service;

import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.util.PhoneNumbers;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * tr: Push Excel: kitleyi indirir, yüklenen satırları okur. Telefon yalnız eşleşme içindir.
 * en: Push Excel: exports the audience and reads uploaded rows. Phone is only for matching.
 */
public final class PushExcelSheet {

    public static final int ROW_MAX = 10_000;
    public static final String[] EXPORT_HEADERS = {"telefon", "ad", "soyad", "marka", "model"};

    private static final DataFormatter FORMATTER = new DataFormatter(Locale.ROOT);
    private static final Set<String> PHONE_HEADERS = Set.of(
            "telefon", "phone", "phonenumber", "telefonnomresi", "nomre", "nömrə"
    );

    private PushExcelSheet() {
    }

    public static byte[] write(List<ExportRow> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("push");
            Row header = sheet.createRow(0);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                header.createCell(i).setCellValue(EXPORT_HEADERS[i]);
            }
            int rowIndex = 1;
            if (rows != null) {
                for (ExportRow item : rows) {
                    Row row = sheet.createRow(rowIndex++);
                    Cell phone = row.createCell(0);
                    phone.setCellValue(item.phone() == null ? "" : item.phone());
                    row.createCell(1).setCellValue(nullToEmpty(item.name()));
                    row.createCell(2).setCellValue(nullToEmpty(item.surname()));
                    row.createCell(3).setCellValue(nullToEmpty(item.brand()));
                    row.createCell(4).setCellValue(nullToEmpty(item.model()));
                }
            }
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new InvalidStatusException("Excel could not be written");
        }
    }

    public static Parsed parse(InputStream in) {
        if (in == null) {
            throw new InvalidStatusException("Excel file is required");
        }
        try (Workbook workbook = WorkbookFactory.create(in)) {
            Sheet sheet = workbook.getNumberOfSheets() == 0 ? null : workbook.getSheetAt(0);
            if (sheet == null) {
                throw new InvalidStatusException("Excel sheet is empty");
            }
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                throw new InvalidStatusException("Excel header row is missing");
            }
            List<String> columns = headersOf(headerRow);
            if (columns.isEmpty() || !"telefon".equals(columns.get(0))) {
                throw new InvalidStatusException("First Excel column must be telefon");
            }
            int phoneIndex = 0;
            List<Map<String, String>> rows = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            int invalid = 0;
            int duplicate = 0;
            int last = sheet.getLastRowNum();
            for (int i = headerRow.getRowNum() + 1; i <= last; i++) {
                Row row = sheet.getRow(i);
                if (row == null || empty(row, columns.size())) {
                    continue;
                }
                Map<String, String> values = valuesOf(row, columns);
                String phone = phoneOf(cellText(row.getCell(phoneIndex)));
                if (phone == null) {
                    invalid++;
                    continue;
                }
                if (!seen.add(phone)) {
                    duplicate++;
                    continue;
                }
                values.put("telefon", phone);
                rows.add(values);
                if (rows.size() > ROW_MAX) {
                    throw new InvalidStatusException("At most " + ROW_MAX + " Excel rows allowed");
                }
            }
            return new Parsed(List.copyOf(canonicalColumns(columns)), List.copyOf(rows), invalid, duplicate);
        } catch (InvalidStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidStatusException("Excel file could not be read");
        }
    }

    public static List<Map<String, String>> canonicalize(List<Map<String, String>> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<Map<String, String>> rows = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Map<String, String> item : raw) {
            if (item == null || item.isEmpty()) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : item.entrySet()) {
                String key = canonicalHeader(entry.getKey());
                if (key.isEmpty()) {
                    continue;
                }
                values.put(key, entry.getValue() == null ? "" : entry.getValue().trim());
            }
            String firstKey = values.isEmpty() ? "" : values.keySet().iterator().next();
            if (!"telefon".equals(firstKey)) {
                throw new InvalidStatusException("First Excel column must be telefon");
            }
            String phone = phoneOf(firstPhone(values));
            if (phone == null) {
                throw new InvalidStatusException("Invalid phone number in Excel rows");
            }
            if (!seen.add(phone)) {
                continue;
            }
            values.put("telefon", phone);
            rows.add(values);
            if (rows.size() > ROW_MAX) {
                throw new InvalidStatusException("At most " + ROW_MAX + " Excel rows allowed");
            }
        }
        return List.copyOf(rows);
    }

    public static String joinAfterPhone(Map<String, String> row) {
        if (row == null || row.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : row.entrySet()) {
            if ("telefon".equals(entry.getKey())) {
                continue;
            }
            String value = entry.getValue();
            if (value == null || value.isBlank()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(value.trim());
        }
        return out.toString();
    }

    public static String phoneOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        if (text.matches("(?i)[+-]?\\d+(\\.\\d+)?e[+-]?\\d+")) {
            try {
                text = new BigDecimal(text).toPlainString();
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (text.endsWith(".0")) {
            text = text.substring(0, text.length() - 2);
        }
        String digits = text.replace(" ", "").replace("-", "").replace("(", "").replace(")", "");
        if (digits.startsWith("+")) {
            digits = digits.substring(1);
        }
        if (digits.matches("994\\d{9}")) {
            return PhoneNumbers.normalize("+" + digits);
        }
        if (digits.matches("0\\d{9}")) {
            return PhoneNumbers.normalize(digits);
        }
        if (digits.matches("\\d{9}")) {
            return PhoneNumbers.normalize("+994" + digits);
        }
        return PhoneNumbers.normalize(text.startsWith("+") ? text : "+" + digits);
    }

    private static List<String> headersOf(Row headerRow) {
        int last = Math.max(headerRow.getLastCellNum(), 0);
        List<String> columns = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < last; i++) {
            String key = canonicalHeader(cellText(headerRow.getCell(i)));
            if (key.isEmpty()) {
                columns.add("");
                continue;
            }
            if (!seen.add(key)) {
                throw new InvalidStatusException("Duplicate Excel column: " + key);
            }
            columns.add(key);
        }
        if (columns.stream().allMatch(String::isEmpty)) {
            throw new InvalidStatusException("Excel header row is missing");
        }
        return columns;
    }

    private static Map<String, String> valuesOf(Row row, List<String> columns) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < columns.size(); i++) {
            String key = columns.get(i);
            if (key == null || key.isEmpty()) {
                continue;
            }
            values.put(key, cellText(row.getCell(i)));
        }
        return values;
    }

    private static boolean empty(Row row, int columns) {
        for (int i = 0; i < columns; i++) {
            if (!cellText(row.getCell(i)).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static String cellText(Cell cell) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            double number = cell.getNumericCellValue();
            if (number == Math.rint(number) && Math.abs(number) < 1_000_000_000_000d) {
                return BigDecimal.valueOf(number).toPlainString();
            }
        }
        return FORMATTER.formatCellValue(cell).trim();
    }

    static String canonicalHeader(String raw) {
        String key = PushCopyFill.normalizeKey(raw);
        if (PHONE_HEADERS.contains(key) || PHONE_HEADERS.contains(raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT))) {
            return "telefon";
        }
        return switch (key) {
            case "name", "firstname" -> "ad";
            case "surname", "lastname" -> "soyad";
            case "brand" -> "marka";
            case "userid", "user" -> "id";
            default -> key;
        };
    }

    private static List<String> canonicalColumns(List<String> columns) {
        List<String> out = new ArrayList<>();
        for (String column : columns) {
            if (column != null && !column.isEmpty() && !out.contains(column)) {
                out.add(column);
            }
        }
        return out;
    }

    private static String firstPhone(Map<String, String> values) {
        if (values.containsKey("telefon")) {
            return values.get("telefon");
        }
        for (String key : PHONE_HEADERS) {
            if (values.containsKey(key)) {
                return values.get(key);
            }
        }
        return null;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public record ExportRow(Long id, String phone, String name, String surname, String brand, String model) {
    }

    public record Parsed(List<String> columns, List<Map<String, String>> rows, int invalidPhoneCount, int duplicatePhoneCount) {
    }
}
