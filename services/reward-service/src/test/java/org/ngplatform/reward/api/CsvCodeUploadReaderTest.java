package org.ngplatform.reward.api;

import org.junit.jupiter.api.Test;
import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.reward.api.generated.model.CodeUpload;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CsvCodeUploadReaderTest {

    final CsvCodeUploadReader reader = new CsvCodeUploadReader();

    CodeUpload read(String csv) throws Exception {
        return reader.readFrom(CodeUpload.class, CodeUpload.class, null, null, null,
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void readsRowsWithOptionalHintAndQuotes() throws Exception {
        CodeUpload u = read("value,expiresAt,valueHint\n"
                + "ABC-1,2027-06-30T00:00:00Z,EUR 50\n"
                + "\"A,\"\"B\"\"\",2027-06-30T00:00:00+02:00,\n");
        assertEquals(2, u.getCodes().size());
        assertEquals("ABC-1", u.getCodes().get(0).getValue());
        assertEquals("EUR 50", u.getCodes().get(0).getValueHint());
        assertEquals(OffsetDateTime.parse("2027-06-30T00:00:00Z"), u.getCodes().get(0).getExpiresAt());
        assertEquals("A,\"B\"", u.getCodes().get(1).getValue());
        assertNull(u.getCodes().get(1).getValueHint());
    }

    @Test
    void refusesAMissingHeaderOrABadDate() {
        assertEquals("VALIDATION_FAILED", assertThrows(PlatformException.class,
                () -> read("ABC,2027-06-30T00:00:00Z\n")).code());
        assertEquals("VALIDATION_FAILED", assertThrows(PlatformException.class,
                () -> read("value,expiresAt\nABC,30/06/2027\n")).code());
    }

    @Test
    void splitsFields() {
        assertEquals(List.of("a", "b,c", ""), CsvCodeUploadReader.fields("a,\"b,c\","));
    }
}
