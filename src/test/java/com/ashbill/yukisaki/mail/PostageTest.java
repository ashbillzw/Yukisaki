package com.ashbill.yukisaki.mail;

import static com.ashbill.yukisaki.currency.CoinPlan.*;
import io.netty.buffer.Unpooled;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import static com.ashbill.yukisaki.mail.Postage.*;

public final class PostageTest {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    private static void receipt(Result result, Source source, int total, int sent, int paid) {
        var reply = new MailChannel.Reply(UUID.randomUUID(), result, UUID.randomUUID(), source, total, sent, paid);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            reply.write(buf);
            buf.writeByte(42); // A following field must survive even when the payment is zero.
            check(reply.equals(MailChannel.Reply.read(buf)) && buf.readByte() == 42);
            if (paid == 0) {
                buf.setIndex(0, buf.writerIndex() - 2); // Remove both the marker and the zero.
                try {
                    MailChannel.Reply.read(buf);
                    throw new AssertionError("Missing payment accepted");
                } catch (IndexOutOfBoundsException expected) {
                    check(!buf.isReadable());
                }
            }
        } finally {
            buf.release();
        }
    }

    public static void main(String[] args) {
        receipt(Result.QUOTE, Source.ACCOUNT, 2, 0, 0);
        receipt(Result.FAILED, Source.CASH, 2, 0, 0);
        receipt(Result.SENT, Source.CASH, 1, 1, 32);
        receipt(Result.PARTIAL, Source.ACCOUNT, 3, 2, 512);

        Letter direct = new Letter("Player", "标题", "正文");
        Letter online = new Letter("@p", "标题", "正文");
        Letter global = new Letter("@a", "标题", "正文");
        check(direct.fee() == 32 && online.fee() == 32 && global.fee() == 512);
        check(online.valid() && global.valid() && direct.valid());
        check(!new Letter("@s", "标题", "正文").valid());
        check(!new Letter("Player", "标题", "§c红").valid());
        check(!new Letter("Player", "标题", "a".repeat(501)).valid());
        check(source(32, 20, () -> 20) == Source.INSUFFICIENT);
        check(source(32, 20, () -> 32) == Source.CASH);
        check(source(32, 32, () -> { throw new AssertionError("Unexpected cash scan"); }) == Source.ACCOUNT);
        LocalDate friday = LocalDate.of(2026, 12, 11);
        Usage usage = new Usage(0, 0, 0);
        for (int i = 0; i < 5; i++) {
            Letter letter = i % 2 == 0 ? direct : online;
            check(usage.check(letter, friday) == Result.QUOTE);
            usage = usage.used(letter, friday);
        }
        check(usage.check(online, friday) == Result.DAILY);
        check(usage.check(global, friday) == Result.QUOTE);
        usage = usage.used(global, friday);
        check(usage.check(direct, friday) == Result.DAILY);
        check(usage.check(online, friday.plusDays(1)) == Result.QUOTE);
        check(usage.check(global, friday.plusDays(2)) == Result.WEEKLY);
        check(usage.check(global, friday.plusDays(3)) == Result.QUOTE);
        var first = Set.of(UUID.randomUUID());
        var offer = new Offer(online, first, Source.CASH);
        check(!offer.equals(new Offer(online, Set.of(UUID.randomUUID()), Source.CASH)));
        check(!offer.equals(new Offer(online, first, Source.ACCOUNT)));
        check(offer.equals(new Offer(online, first, Source.CASH)));
        int[] values = {1, 8, 16, 64, 512, 4096};
        for (int fee : new int[]{32, 512}) {
            // Exhaust all small wallets and compare against a bounded subset-sum oracle.
            for (int mask = 0; mask < 4096; mask++) {
                int[] counts = new int[values.length];
                int total = 0;
                for (int i = 0; i < values.length; i++) {
                    counts[i] = (mask >> (2 * i)) & 3;
                    total += counts[i] * values[i];
                }
                if (total < fee) continue;
                int[] take = plan(fee, values, counts);
                int paid = 0;
                boolean[] possible = new boolean[fee + 4097];
                possible[0] = true;
                for (int i = 0; i < values.length; i++) {
                    check(take[i] >= 0 && take[i] <= counts[i]);
                    paid += take[i] * values[i];
                    for (int k = 0; k < counts[i]; k++)
                        for (int j = possible.length - 1; j >= values[i]; j--)
                            possible[j] |= possible[j - values[i]];
                }
                int best = fee;
                while (!possible[best]) best++;
                check(paid == best);
            }
        }
        System.out.println("Postage checks passed");
    }
}
