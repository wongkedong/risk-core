package com.risk.arch;

import org.w3c.dom.Comment;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * ClickHouse Mapper XML 纯 Java 静态扫描工具。
 * 离线解析 MyBatis mapper XML，对 SQL-01a/b/c、SQL-02、SQL-03 做确定性匹配。
 */
final class CkSqlLinter {

    static final String SQL_01A = "SQL-01a";
    static final String SQL_01B = "SQL-01b";
    static final String SQL_01C = "SQL-01c";
    static final String SQL_02 = "SQL-02";
    static final String SQL_03 = "SQL-03";

    private static final Pattern SELECT_STAR =
            Pattern.compile("\\bSELECT\\s+(?:[A-Za-z0-9_]+\\.)?\\*", Pattern.CASE_INSENSITIVE);
    private static final Pattern FINAL =
            Pattern.compile("\\bFINAL\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern JOIN =
            Pattern.compile("\\bJOIN\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DWD_TRN_TRADE =
            Pattern.compile("\\bdwd_trn_trade\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COUNT_CALL =
            Pattern.compile("\\bCOUNT\\s*\\(", Pattern.CASE_INSENSITIVE);
    private static final Pattern LIMIT =
            Pattern.compile("\\bLIMIT\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALLOW_JOIN_COMMENT =
            Pattern.compile("@allow-ck-join\\s*:\\s*\\S+", Pattern.CASE_INSENSITIVE);

    private CkSqlLinter() {
    }

    /** 单条违规记录。 */
    record Violation(String rule, String location, String message) {
        @Override
        public String toString() {
            return "[" + rule + "] " + location + ": " + message;
        }
    }

    /** 扫描目录下全部 .xml 文件；目录不存在或无 XML 时返回空列表。 */
    static List<Violation> lintDirectory(Path ckDir) {
        if (ckDir == null || !Files.isDirectory(ckDir)) {
            return List.of();
        }
        List<Path> xmlFiles;
        try (Stream<Path> stream = Files.walk(ckDir)) {
            xmlFiles = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".xml"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to scan CK mapper directory: " + ckDir, e);
        }
        List<Violation> violations = new ArrayList<>();
        for (Path file : xmlFiles) {
            violations.addAll(lintFile(file));
        }
        return List.copyOf(violations);
    }

    /** 扫描单个 XML 文件。 */
    static List<Violation> lintFile(Path xmlFile) {
        try {
            String xml = Files.readString(xmlFile, StandardCharsets.UTF_8);
            return lintXml(xmlFile.toString().replace('\\', '/'), xml);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read CK mapper XML: " + xmlFile, e);
        }
    }

    /** 扫描内存中的 XML 字符串。 */
    static List<Violation> lintXml(String sourceName, String xml) {
        Document document = parse(xml);
        List<Violation> violations = new ArrayList<>();
        List<Element> statements = new ArrayList<>();
        collectStatements(document.getDocumentElement(), statements);
        for (int i = 0; i < statements.size(); i++) {
            Element statement = statements.get(i);
            String tag = statement.getTagName().toLowerCase();
            String id = statement.getAttribute("id");
            String location = sourceName + "#" + (id.isEmpty() ? tag + "[" + i + "]" : id);
            if (!"select".equals(tag)) {
                violations.add(new Violation(SQL_01A, location,
                        "Write statement <" + tag + "> is forbidden in CK mapper XML"));
                continue;
            }
            String sql = normalizeSql(statement.getTextContent());
            lintSelect(location, sql, isJoinWhitelisted(statement), violations);
        }
        return List.copyOf(violations);
    }

    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setIgnoringComments(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
            return builder.parse(new InputSource(new StringReader(xml)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse CK mapper XML: " + e.getMessage(), e);
        }
    }

    private static void collectStatements(Node node, List<Element> statements) {
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            Element element = (Element) child;
            String tag = element.getTagName().toLowerCase();
            if ("select".equals(tag) || "insert".equals(tag) || "update".equals(tag) || "delete".equals(tag)) {
                statements.add(element);
            } else {
                collectStatements(element, statements);
            }
        }
    }

    private static String normalizeSql(String raw) {
        return raw == null ? "" : raw.replaceAll("\\s+", " ").trim();
    }

    private static void lintSelect(String location, String sql, boolean joinWhitelisted,
                                   List<Violation> violations) {
        Matcher selectStar = SELECT_STAR.matcher(sql);
        if (selectStar.find()) {
            violations.add(new Violation(SQL_01B, location,
                    "SELECT * is forbidden: \"" + selectStar.group() + "\""));
        }
        Matcher finalMatcher = FINAL.matcher(sql);
        if (finalMatcher.find()) {
            violations.add(new Violation(SQL_01C, location,
                    "ClickHouse FINAL is forbidden: \"" + finalMatcher.group() + "\""));
        }
        Matcher joinMatcher = JOIN.matcher(sql);
        if (joinMatcher.find() && !joinWhitelisted) {
            violations.add(new Violation(SQL_02, location,
                    "JOIN is forbidden without <!-- @allow-ck-join: <reason> --> whitelist"));
        }
        if (DWD_TRN_TRADE.matcher(sql).find()
                && !COUNT_CALL.matcher(sql).find()
                && !LIMIT.matcher(sql).find()) {
            violations.add(new Violation(SQL_03, location,
                    "dwd_trn_trade detail query must contain LIMIT (COUNT aggregation excepted)"));
        }
    }

    private static boolean isJoinWhitelisted(Element select) {
        Node previous = select.getPreviousSibling();
        while (previous != null) {
            if (previous.getNodeType() == Node.COMMENT_NODE) {
                if (matchesAllowJoin(previous.getNodeValue())) {
                    return true;
                }
            } else if (previous.getNodeType() != Node.TEXT_NODE
                    || !previous.getNodeValue().trim().isEmpty()) {
                break;
            }
            previous = previous.getPreviousSibling();
        }
        return containsAllowJoinDescendant(select);
    }

    private static boolean containsAllowJoinDescendant(Node node) {
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.COMMENT_NODE) {
                if (matchesAllowJoin(child.getNodeValue())) {
                    return true;
                }
            } else if (child.getNodeType() == Node.ELEMENT_NODE
                    && containsAllowJoinDescendant(child)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesAllowJoin(String commentText) {
        return commentText != null && ALLOW_JOIN_COMMENT.matcher(commentText).find();
    }
}
