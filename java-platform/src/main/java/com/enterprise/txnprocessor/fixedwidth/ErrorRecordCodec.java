package com.enterprise.txnprocessor.fixedwidth;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.domain.ErrorRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Fixed-width parser/writer for ERRREC.cpy (180-byte record layout).
 */
@Component
public class ErrorRecordCodec {

    public static final int RECORD_LENGTH = 180;

    public ErrorRecord parse(String rawLine) {
        String line = padLine(rawLine, RECORD_LENGTH);
        return new ErrorRecord(
                parseUnsignedLong(line.substring(0, 10)),
                parseUnsignedLong(line.substring(10, 20)),
                line.substring(20, 28),
                line.substring(28, 34),
                line.substring(34, 37),
                line.substring(37, 38),
                line.substring(38, 46),
                line.substring(46, 96),
                line.substring(96, 108),
                line.substring(108, 120),
                parseUnsignedDecimal(line.substring(120, 135), 2),
                line.substring(135, 138),
                line.substring(138, 139)
        );
    }

    public String format(ErrorRecord r) {
        String full = formatUnsignedLong(r.sequenceNum(), 10)
                + formatUnsignedLong(r.txnSequence(), 10)
                + padRight(r.date(), 8)
                + padRight(r.time(), 6)
                + padRight(r.code(), 3)
                + padRight(r.severity(), 1)
                + padRight(r.programId(), 8)
                + padRight(r.description(), 50)
                + padRight(r.sourceAccount(), 12)
                + padRight(r.targetAccount(), 12)
                + formatUnsignedDecimal(r.amount(), 13, 2)
                + padRight(r.originalType(), 3)
                + padRight(r.reprocessFlag(), 1)
                + " ".repeat(41);
        return stripTrailingSpaces(full);
    }

    public List<ErrorRecord> readFile(Path path) throws IOException {
        return Files.readAllLines(path, StandardCharsets.ISO_8859_1).stream()
                .filter(l -> !l.isEmpty())
                .map(this::parse)
                .toList();
    }

    public void writeFile(Path path, List<ErrorRecord> records) throws IOException {
        Files.createDirectories(path.getParent());
        StringBuilder sb = new StringBuilder(records.size() * (RECORD_LENGTH + System.lineSeparator().length()));
        for (ErrorRecord record : records) {
            sb.append(format(record)).append(System.lineSeparator());
        }
        Files.write(path, sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
}
