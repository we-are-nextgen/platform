package org.ngplatform.reward.api;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.ext.MessageBodyReader;
import jakarta.ws.rs.ext.Provider;
import org.ngplatform.platform.errors.Errors;
import org.ngplatform.platform.errors.FieldError;
import org.ngplatform.reward.api.generated.model.CodeInput;
import org.ngplatform.reward.api.generated.model.CodeUpload;

import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * uploadCodes as text/csv (contract: header row value,expiresAt,valueHint). Fields may be double-quoted; a quote
 * inside a quoted field is doubled. The rows become the same CodeUpload the JSON form gives.
 */
@Provider
@Consumes("text/csv")
public class CsvCodeUploadReader implements MessageBodyReader<CodeUpload> {

    static final List<String> HEADER = List.of("value", "expiresAt", "valueHint");

    @Override
    public boolean isReadable(Class<?> type, Type genericType, Annotation[] annotations, MediaType mediaType) {
        return type == CodeUpload.class;
    }

    @Override
    public CodeUpload readFrom(Class<CodeUpload> type, Type genericType, Annotation[] annotations,
                               MediaType mediaType, MultivaluedMap<String, String> headers, InputStream body)
            throws IOException {
        String text = new String(body.readAllBytes(), StandardCharsets.UTF_8);
        List<String> lines = text.lines().filter(l -> !l.isBlank()).toList();
        if (lines.isEmpty() || !header(lines.get(0))) {
            throw invalid("body", "CSV_HEADER", "The first row must be value,expiresAt,valueHint");
        }
        List<CodeInput> codes = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            List<String> f = fields(lines.get(i));
            if (f.size() < 2 || f.size() > 3) {
                throw invalid("row " + i, "CSV_ROW", "Each row has value,expiresAt and an optional valueHint");
            }
            OffsetDateTime expiresAt;
            try {
                expiresAt = OffsetDateTime.parse(f.get(1).strip());
            } catch (DateTimeParseException e) {
                throw invalid("row " + i, "CSV_EXPIRY", "expiresAt must be an ISO 8601 date-time with offset");
            }
            String hint = f.size() == 3 && !f.get(2).isBlank() ? f.get(2).strip() : null;
            codes.add(new CodeInput().value(f.get(0)).expiresAt(expiresAt).valueHint(hint));
        }
        return new CodeUpload().codes(codes);
    }

    private static boolean header(String line) {
        List<String> f = fields(line).stream().map(String::strip).toList();
        return f.equals(HEADER) || f.equals(HEADER.subList(0, 2));
    }

    static List<String> fields(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else if (ch == '"') {
                    quoted = false;
                } else {
                    cur.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        out.add(cur.toString());
        return out;
    }

    private static RuntimeException invalid(String field, String code, String message) {
        return Errors.validation(List.of(new FieldError(field, code, message)));
    }
}
