package com.risk.platform.export;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 流式 CSV 写出器：自动写 UTF-8 BOM，RFC 4180 转义，纯文本公式注入安全前缀处理。
 */
public class StreamingCsvWriter implements Closeable {

    private static final char BOM = '\uFEFF';
    private static final String CRLF = "\r\n";
    private static final char[] FORMULA_PREFIXES = {'=', '+', '-', '@'};

    private final BufferedWriter writer;

    public StreamingCsvWriter(OutputStream outputStream) throws IOException {
        if (outputStream == null) {
            throw new IOException("CSV 输出流不能为空");
        }
        this.writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        this.writer.write(BOM);
    }

    public void writeRow(List<String> cells) throws IOException {
        if (cells != null) {
            for (int i = 0; i < cells.size(); i++) {
                if (i > 0) {
                    writer.write(',');
                }
                writer.write(escapeCell(cells.get(i)));
            }
        }
        writer.write(CRLF);
    }

    public void writeRow(String... cells) throws IOException {
        writeRow(cells == null ? null : List.of(cells));
    }

    public void flush() throws IOException {
        writer.flush();
    }

    @Override
    public void close() throws IOException {
        writer.close();
    }

    static String escapeCell(String rawValue) {
        String value = rawValue == null ? "" : rawValue;
        String safe = guardFormula(value);
        if (needsQuoting(safe)) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    private static String guardFormula(String value) {
        if (value.isEmpty() || "--".equals(value)) {
            return value;
        }
        char first = value.charAt(0);
        boolean formulaPrefix = false;
        for (char prefix : FORMULA_PREFIXES) {
            if (first == prefix) {
                formulaPrefix = true;
                break;
            }
        }
        if (!formulaPrefix || isNumericLike(value)) {
            return value;
        }
        return "'" + value;
    }

    private static boolean isNumericLike(String value) {
        String candidate = value.trim();
        if (candidate.endsWith("%")) {
            candidate = candidate.substring(0, candidate.length() - 1).trim();
        }
        int spaceIndex = candidate.indexOf(' ');
        if (spaceIndex > 0) {
            candidate = candidate.substring(0, spaceIndex);
        }
        candidate = candidate.replace(",", "");
        return candidate.matches("[+-]?\\d+(?:\\.\\d+)?");
    }

    private static boolean needsQuoting(String value) {
        return value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
    }
}
