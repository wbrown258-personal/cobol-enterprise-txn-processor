package com.enterprise.txnprocessor.fixedwidth;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.domain.AccountRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Fixed-width parser/writer for ACTREC.cpy (200-byte record layout).
 */
@Component
public class AccountRecordCodec {

    public static final int RECORD_LENGTH = 200;

    public AccountRecord parse(String rawLine) {
        String line = padLine(rawLine, RECORD_LENGTH);
        return new AccountRecord(
                line.substring(0, 12),
                line.substring(12, 42),
                line.substring(42, 45),
                line.substring(45, 46),
                line.substring(46, 47),
                line.substring(47, 50),
                parseSignedDecimal(line.substring(50, 65), 2),
                parseSignedDecimal(line.substring(65, 80), 2),
                parseUnsignedDecimal(line.substring(80, 95), 2),
                parseUnsignedDecimal(line.substring(95, 110), 2),
                parseUnsignedInt(line.substring(110, 115)),
                parseUnsignedDecimal(line.substring(115, 130), 2),
                parseUnsignedDecimal(line.substring(130, 145), 2),
                parseUnsignedDecimal(line.substring(145, 160), 2),
                parseUnsignedDecimal(line.substring(160, 163), 2),
                line.substring(163, 167),
                line.substring(167, 175),
                line.substring(175, 183),
                line.substring(183, 189)
        );
    }

    public String format(AccountRecord r) {
        String full = padRight(r.accountNum(), 12)
                + padRight(r.accountName(), 30)
                + padRight(r.accountType(), 3)
                + padRight(r.tier(), 1)
                + padRight(r.status(), 1)
                + padRight(r.currency(), 3)
                + formatSignedDecimal(r.openingBalance(), 13, 2)
                + formatSignedDecimal(r.currentBalance(), 13, 2)
                + formatUnsignedDecimal(r.dailyDebitTotal(), 13, 2)
                + formatUnsignedDecimal(r.dailyCreditTotal(), 13, 2)
                + formatUnsignedLong(r.dailyTxnCount(), 5)
                + formatUnsignedDecimal(r.dailyXfrTotal(), 13, 2)
                + formatUnsignedDecimal(r.dailyXfrLimit(), 13, 2)
                + formatUnsignedDecimal(r.overdraftLimit(), 13, 2)
                + formatUnsignedDecimal(r.riskWeight(), 1, 2)
                + padRight(r.sectorCode(), 4)
                + padRight(r.openDate(), 8)
                + padRight(r.lastTxnDate(), 8)
                + padRight(r.branchCode(), 6)
                + " ".repeat(11);
        return stripTrailingSpaces(full);
    }

    public List<AccountRecord> readFile(Path path) throws IOException {
        return Files.readAllLines(path, StandardCharsets.ISO_8859_1).stream()
                .filter(l -> !l.isEmpty())
                .map(this::parse)
                .toList();
    }

    public void writeFile(Path path, List<AccountRecord> records) throws IOException {
        Files.createDirectories(path.getParent());
        StringBuilder sb = new StringBuilder(records.size() * (RECORD_LENGTH + System.lineSeparator().length()));
        for (AccountRecord record : records) {
            sb.append(format(record)).append(System.lineSeparator());
        }
        Files.write(path, sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }
}
