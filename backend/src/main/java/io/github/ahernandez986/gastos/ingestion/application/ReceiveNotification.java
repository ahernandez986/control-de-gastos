package io.github.ahernandez986.gastos.ingestion.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.ahernandez986.gastos.auth.CaptureTokens;
import io.github.ahernandez986.gastos.auth.UnexpectedErrors;
import io.github.ahernandez986.gastos.cards.NotificationCards;
import io.github.ahernandez986.gastos.cards.NotificationCards.RegisteredCard;
import io.github.ahernandez986.gastos.ingestion.domain.BanamexParser;
import io.github.ahernandez986.gastos.ingestion.domain.BanorteParser;
import io.github.ahernandez986.gastos.ingestion.domain.NotificationText;
import io.github.ahernandez986.gastos.ingestion.domain.PurchaseNotice;
import io.github.ahernandez986.gastos.ingestion.domain.Reading;
import io.github.ahernandez986.gastos.ingestion.domain.Reason;
import io.github.ahernandez986.gastos.ingestion.domain.Source;
import io.github.ahernandez986.gastos.ingestion.domain.Status;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.CancelledPurchase;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.Cancellation;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.CapturedPurchase;
import io.github.ahernandez986.gastos.transactions.CapturedPurchases.Outcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Saves a notification and then reads it, in two transactions: whatever fails while reading, the text is
 * still there for the person. Both lock the user first, so their captures go one by one.
 */
@Service
public class ReceiveNotification {

	/** What nobody receives in a day, and it keeps a stolen token from filling the database. */
	static final int MAX_PER_DAY = 200;

	/** The bank sends it at once, but the phone can be without network. */
	private static final int DAYS_TO_ARRIVE = 7;

	private static final ZoneId ZONE = ZoneId.of("America/Mexico_City");

	private static final Logger LOG = LoggerFactory.getLogger(ReceiveNotification.class);

	private final CaptureTokens tokens;

	private final IngestionStore notifications;

	private final NotificationCards cards;

	private final CapturedPurchases purchases;

	private final TransactionOperations transaction;

	private final UnexpectedErrors errors;

	private final Clock clock;

	private final BanamexParser banamex = new BanamexParser();

	private final BanorteParser banorte = new BanorteParser();

	ReceiveNotification(CaptureTokens tokens, IngestionStore notifications, NotificationCards cards,
			CapturedPurchases purchases, TransactionOperations transaction, UnexpectedErrors errors, Clock clock) {
		this.tokens = tokens;
		this.notifications = notifications;
		this.cards = cards;
		this.purchases = purchases;
		this.transaction = transaction;
		this.errors = errors;
		this.clock = clock;
	}

	/** Says nothing about the purchase, because whoever has the token cannot read anything. */
	public enum Result {

		/** Also if it had already been recorded, and if it cancelled a purchase. */
		RECORDED,

		/** It waits for the person. */
		PENDING,

		/** Nothing was kept, or the person had already discarded it. */
		IGNORED

	}

	/**
	 * @return empty if the token does not work
	 * @throws DailyLimitException if the user has no more today
	 */
	public Optional<Result> receive(String token, Source source, NotificationText text) {
		UUID id = UUID.randomUUID();
		Optional<Result> saved = transaction
			.execute(status -> tokens.useAndLockUser(token).map(userId -> save(userId, id, source, text)));
		if (!saved.equals(Optional.of(Result.PENDING))) {
			return saved;
		}
		try {
			// If the token ended in between, the text waits for the person, or went with the account.
			return Optional.of(transaction.execute(status -> tokens.useAndLockUser(token)
				.map(userId -> read(userId, id, source, text))
				.orElse(Result.PENDING)));
		}
		catch (RuntimeException ex) {
			// Without its message, which could hold personal data.
			LOG.warn("A notification could not be read: {}", ex.getClass().getName());
			errors.report(ex);
			return Optional.of(Result.PENDING);
		}
	}

	private Result save(UUID userId, UUID id, Source source, NotificationText text) {
		if (!text.hasAmount()) {
			return Result.IGNORED;
		}
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, ZONE);
		if (notifications.countSince(userId, today.atStartOfDay(ZONE).toInstant()) >= MAX_PER_DAY) {
			throw new DailyLimitException(Duration.between(now, today.plusDays(1).atStartOfDay(ZONE)));
		}
		notifications.add(id, userId, source, text, now);
		return Result.PENDING;
	}

	private Result read(UUID userId, UUID id, Source source, NotificationText text) {
		// The person may have resolved it since it was saved.
		Status status = notifications.statusOf(userId, id).orElse(Status.PENDING);
		if (status != Status.PENDING) {
			return resultOf(status);
		}
		// Without a moment, two equal texts can be two purchases.
		if (text.hasMoment()) {
			notifications.deleteUnreadCopies(userId, id, source, text);
			Optional<Status> sameText = notifications.sameText(userId, id, source, text);
			if (sameText.isPresent()) {
				notifications.delete(userId, id);
				return resultOf(sameText.get());
			}
		}
		Reading reading = switch (source) {
			case BANAMEX_APP -> banamex.read(text);
			case BANORTE_APP -> banorte.read(text);
		};
		return switch (reading) {
			case Reading.NotOfCredit ignored -> {
				notifications.deleteUnreadCopies(userId, id, source, text);
				notifications.delete(userId, id);
				yield Result.IGNORED;
			}
			case Reading.Unknown ignored -> leavePending(userId, id, Reason.UNKNOWN_TEXT, null);
			case Reading.Purchase(PurchaseNotice notice) -> {
				notifications.deleteUnreadCopies(userId, id, source, text);
				// Without its moment, two equal ones can be two purchases.
				Optional<Status> samePurchase = notice.operatedAt() == null ? Optional.empty()
						: notifications.samePurchase(userId, id, source, notice);
				if (samePurchase.isPresent()) {
					notifications.delete(userId, id);
					yield resultOf(samePurchase.get());
				}
				yield switch (notice.type()) {
					case PURCHASE -> record(userId, id, source, notice);
					case CANCELLATION -> cancel(userId, id, source, notice);
				};
			}
		};
	}

	private static Result resultOf(Status status) {
		return switch (status) {
			case PENDING -> Result.PENDING;
			case RECORDED -> Result.RECORDED;
			case DISCARDED -> Result.IGNORED;
		};
	}

	private Result record(UUID userId, UUID id, Source source, PurchaseNotice notice) {
		if (notice.possibleWithdrawal()) {
			return leavePending(userId, id, Reason.POSSIBLE_WITHDRAWAL, notice);
		}
		List<RegisteredCard> found = choose(cardsOf(userId, source, notice));
		if (found.size() != 1) {
			return leavePending(userId, id, found.isEmpty() ? Reason.UNKNOWN_CARD : Reason.SEVERAL_CARDS, notice);
		}
		if (notice.operatedAt() == null) {
			return leavePending(userId, id, Reason.MISSING_TIME, notice);
		}
		RegisteredCard card = found.getFirst();
		Outcome outcome = purchases.record(userId, id, new CapturedPurchase(card.accountId(), card.cardId(),
				notice.operatedAt().toLocalDate(), notice.amount(), notice.merchant()));
		if (outcome.rejection() != null) {
			return leavePending(userId, id, switch (outcome.rejection()) {
				case INVALID_DATA -> Reason.INVALID_DATA;
				case DATE_OUT_OF_RANGE -> Reason.DATE_OUT_OF_RANGE;
				case ACCOUNT_ARCHIVED -> Reason.ACCOUNT_ARCHIVED;
				case DAILY_LIMIT_REACHED -> Reason.DAILY_LIMIT_REACHED;
			}, notice);
		}
		notifications.markRecorded(userId, id, notice, outcome.transactionId());
		return Result.RECORDED;
	}

	/** With any card of that ending, also the ones that are no longer used: the purchase already has its own. */
	private Result cancel(UUID userId, UUID id, Source source, PurchaseNotice notice) {
		LocalDate date = notice.operatedAt().toLocalDate();
		LocalDate today = LocalDate.ofInstant(clock.instant(), ZONE);
		// The text decides which purchases are searched, so an old one cannot reach the periods that ended long ago.
		if (date.isAfter(today) || date.isBefore(today.minusDays(DAYS_TO_ARRIVE))) {
			return leavePending(userId, id, Reason.DATE_OUT_OF_RANGE, notice);
		}
		Set<UUID> found = cardsOf(userId, source, notice).stream().map(RegisteredCard::cardId).collect(Collectors.toSet());
		if (found.isEmpty()) {
			return leavePending(userId, id, Reason.UNKNOWN_CARD, notice);
		}
		Cancellation cancellation = purchases.cancel(userId,
				new CancelledPurchase(found, date, notice.amount(), notice.merchant(),
						notifications.merchantsOf(userId, source, notice.amount())));
		if (cancellation.obstacle() != null) {
			return leavePending(userId, id, switch (cancellation.obstacle()) {
				case NOT_FOUND -> Reason.PURCHASE_NOT_FOUND;
				case SEVERAL -> Reason.SEVERAL_PURCHASES;
				case WITH_REFUNDS -> Reason.PURCHASE_WITH_REFUNDS;
			}, notice);
		}
		notifications.markRecorded(userId, id, notice, cancellation.transactionId());
		return Result.RECORDED;
	}

	private List<RegisteredCard> cardsOf(UUID userId, Source source, PurchaseNotice notice) {
		return switch (source) {
			case BANAMEX_APP -> cards.withBanamexEnding(userId, notice.ending());
			case BANORTE_APP -> cards.withBanorteEnding(userId, notice.ending());
		};
	}

	/** An ending can return in another account. The card in use is the one that bought. */
	private static List<RegisteredCard> choose(List<RegisteredCard> found) {
		List<RegisteredCard> inUse = found.stream().filter(card -> card.active() && !card.archived()).toList();
		return inUse.isEmpty() ? found : inUse;
	}

	private Result leavePending(UUID userId, UUID id, Reason reason, PurchaseNotice notice) {
		// A merchant that is not allowed can be the number of a card, whatever the reason to wait.
		notifications.leavePending(userId, id, reason, notice, notice != null && purchases.accepts(notice.merchant()));
		return Result.PENDING;
	}

}
