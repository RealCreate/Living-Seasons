package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import org.jspecify.annotations.Nullable;

/** Where hoppers, pipes and the machines of other mods put things in. It takes one kind at a time, and only for good once they are sure. */
abstract class Inlet<T extends TransferVariant<?>> extends SnapshotParticipant<Inlet.In<T>> implements InsertionOnlyStorage<T> {
	record In<T>(@Nullable T what, long n) {
	}

	private final long most;
	private In<T> in = new In<>(null, 0);

	/** @param most how many at once */
	Inlet(long most) {
		this.most = most;
	}

	abstract long room(T what);

	abstract void arrive(T what, long n);

	@Override
	public long insert(T what, long max, TransactionContext transaction) {
		if (what.isBlank() || max <= 0 || in.what != null && !in.what.equals(what)) {
			return 0;
		}
		long n = Math.min(max, Math.min(most, room(what)) - in.n);
		if (n <= 0) {
			return 0;
		}
		updateSnapshots(transaction);
		in = new In<>(what, in.n + n);
		return n;
	}

	@Override
	protected In<T> createSnapshot() {
		return in;
	}

	@Override
	protected void readSnapshot(In<T> snapshot) {
		in = snapshot;
	}

	@Override
	protected void onFinalCommit() {
		In<T> done = in;
		in = new In<>(null, 0);
		if (done.what != null && done.n > 0) {
			arrive(done.what, done.n);
		}
	}
}
