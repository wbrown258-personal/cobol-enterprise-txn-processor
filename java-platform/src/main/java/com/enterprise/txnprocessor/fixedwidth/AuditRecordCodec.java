package com.enterprise.txnprocessor.fixedwidth;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.domain.AuditRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Fixed-width parser/writer for AUDREC.cpy (250-byte record layout).
 */
@Component
public class AuditRecordCodec {

    public static final int RECORD_LENGTH = 250;

    public AuditRecord parse(String rawLine) {
        String line = padLine(rawLine, RECORD_LENGTH);
        return new AuditRecord(
                parseUnsignedLong(line.substring(0, 10)),
                line.substring(10, 18),
                line.substring(18, 24),
                line.substring(24, 32),
                line.substring(32, 35),
                parseUnsignedLong(line.substring(35, 45)),
                line.substring(45, 57),
                parseUnsignedDecimal(line.substring(57, 72), 2),
                parseSignedDecimal(line.substring(72, 87), 2),
                parseSignedDecimal(line.substring(87, 102), 2),
                line.substring(102, 110),
                line.substring(110, 160),
                line.substring(160, 176),
                line.substring(176, 192),
                line.substring(192, 193)
        );
    }

    public String format(AuditRecord r) {
        String full = formatUnsignedLong(r.sequenceNum(), 10)
                + padRight(r.date(), 8)
                + padRight(r.time(), 6)
                + padRight(r.programId(), 8)
                + padRight(r.actionCode(), 3)
                + formatUnsignedLong(r.txnSequence(), 10)
                + padRight(r.accountNum(), 12)
                + formatUnsignedDecimal(r.amount(), 13, 2)
                + formatSignedDecimal(r.beforeBalance(), 13, 2)
                + formatSignedDecimal(r.afterBalance(), 13, 2)
                + padRight(r.operatorId(), 8)
                + padRight(r.description(), 50)
                + padRight(r.prevHash(), 16)
                + padRight(r.currHash(), 16)
                + padRight(r.chainStatus(), 1)
                + " ".repeat(57);
        return stripTrailingSpaces(full);
    }

    public List<AuditRecord> readFile(Path path) throws IOException {
        return Files.readAllLines(path, StandardCharsets.ISO_8859_1).stream()
                .filter(l -> !l.isEmpty())
                .map(this::parse)
                .toList();
    }

    public void writeFile(Path path, List<AuditRecord> records) throws IOException {
        Files.createDirectories(path.getParent());
        StringBuilder sb = new StringBuilder(records.size() * (RECORD_LENGTH + System.lineSeparator().length()));
        for (AuditRecord record : records) {
            sb.append(format(record)).append(System.lineSeparator());
        }
        Files.write(path, sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
}
