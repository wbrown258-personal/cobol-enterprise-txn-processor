package com.enterprise.txnprocessor.fixedwidth;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.domain.TransactionRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Fixed-width parser/writer for TXNREC.cpy (200-byte record layout).
 */
@Component
public class TransactionRecordCodec {

    public static final int RECORD_LENGTH = 200;

    public TransactionRecord parse(String rawLine) {
        String line = padLine(rawLine, RECORD_LENGTH);
        return new TransactionRecord(
                parseUnsignedLong(line.substring(0, 10)),
                line.substring(10, 18),
                line.substring(18, 24),
                line.substring(24, 27),
                line.substring(27, 39),
                line.substring(39, 51),
                parseUnsignedDecimal(line.substring(51, 66), 2),
                line.substring(66, 69),
                line.substring(69, 109),
                line.substring(109, 117),
                line.substring(117, 123),
                line.substring(123, 127),
                line.substring(127, 128),
                line.substring(128, 131),
                parseUnsignedInt(line.substring(131, 137)),
                line.substring(137, 153)
        );
    }

    public String format(TransactionRecord r) {
        String full = formatUnsignedLong(r.sequenceNum(), 10)
                + padRight(r.date(), 8)
                + padRight(r.time(), 6)
                + padRight(r.type(), 3)
                + padRight(r.sourceAccount(), 12)
                + padRight(r.targetAccount(), 12)
                + formatUnsignedDecimal(r.amount(), 13, 2)
                + padRight(r.currency(), 3)
                + padRight(r.description(), 40)
                + padRight(r.operatorId(), 8)
                + padRight(r.branchCode(), 6)
                + padRight(r.reasonCode(), 4)
                + padRight(r.status(), 1)
                + padRight(r.errorCode(), 3)
                + formatUnsignedLong(r.batchId(), 6)
                + padRight(r.checksum(), 16)
                + " ".repeat(47);
        return stripTrailingSpaces(full);
    }

    public List<TransactionRecord> readFile(Path path) throws IOException {
        return Files.readAllLines(path, StandardCharsets.ISO_8859_1).stream()
                .filter(l -> !l.isEmpty())
                .map(this::parse)
                .toList();
    }

    public void writeFile(Path path, List<TransactionRecord> records) throws IOException {
        Files.createDirectories(path.getParent());
        StringBuilder sb = new StringBuilder(records.size() * (RECORD_LENGTH + System.lineSeparator().length()));
        for (TransactionRecord record : records) {
            sb.append(format(record)).append(System.lineSeparator());
        }
        Files.write(path, sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
}
