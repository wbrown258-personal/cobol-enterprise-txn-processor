package com.enterprise.txnprocessor.fixedwidth;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.domain.JournalEntry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Fixed-width parser/writer for JRNREC.cpy (150-byte record layout).
 */
@Component
public class JournalEntryCodec {

    public static final int RECORD_LENGTH = 150;

    public JournalEntry parse(String rawLine) {
        String line = padLine(rawLine, RECORD_LENGTH);
        return new JournalEntry(
                parseUnsignedLong(line.substring(0, 10)),
                parseUnsignedLong(line.substring(10, 20)),
                line.substring(20, 28),
                line.substring(28, 34),
                line.substring(34, 46),
                line.substring(46, 58),
                parseUnsignedDecimal(line.substring(58, 73), 2),
                line.substring(73, 76),
                line.substring(76, 116),
                line.substring(116, 124),
                line.substring(124, 125)
        );
    }

    public String format(JournalEntry r) {
        String full = formatUnsignedLong(r.entryNum(), 10)
                + formatUnsignedLong(r.txnSequence(), 10)
                + padRight(r.date(), 8)
                + padRight(r.time(), 6)
                + padRight(r.debitAccount(), 12)
                + padRight(r.creditAccount(), 12)
                + formatUnsignedDecimal(r.amount(), 13, 2)
                + padRight(r.entryType(), 3)
                + padRight(r.description(), 40)
                + padRight(r.programId(), 8)
                + padRight(r.status(), 1)
                + " ".repeat(25);
        return stripTrailingSpaces(full);
    }

    public List<JournalEntry> readFile(Path path) throws IOException {
        return Files.readAllLines(path, StandardCharsets.ISO_8859_1).stream()
                .filter(l -> !l.isEmpty())
                .map(this::parse)
                .toList();
    }

    public void writeFile(Path path, List<JournalEntry> records) throws IOException {
        Files.createDirectories(path.getParent());
        StringBuilder sb = new StringBuilder(records.size() * (RECORD_LENGTH + System.lineSeparator().length()));
        for (JournalEntry record : records) {
            sb.append(format(record)).append(System.lineSeparator());
        }
        Files.write(path, sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
}
