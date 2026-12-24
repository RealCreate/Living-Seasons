package net.livingseasons.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.story.StoryBook.Chapter;
import net.livingseasons.story.StoryBook.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * How far a player is in the quest line. Never changes: every change makes a new one, so that it is saved and sent.
 *
 * @param chapter the number of the chapter, or that after the last one when all is done
 * @param town    the village where this step began, which is not the one to look for
 * @param target  the village where someone can be found
 */
public record Story(int chapter, int step, int progress, String town, Optional<Target> target) {
	public static final Story BEGIN = new Story(0, 0, 0, "", Optional.empty());

	/** @param id as in {@link net.livingseasons.villagers.Towns.Town} */
	public record Target(String id, BlockPos pos) {
		static final Codec<Target> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(Target::id),
			BlockPos.CODEC.fieldOf("pos").forGetter(Target::pos)
		).apply(i, Target::new));
	}

	static final Codec<Story> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("chapter").forGetter(Story::chapter),
		Codec.INT.fieldOf("step").forGetter(Story::step),
		Codec.INT.optionalFieldOf("progress", 0).forGetter(Story::progress),
		Codec.STRING.optionalFieldOf("town", "").forGetter(Story::town),
		Target.CODEC.optionalFieldOf("target").forGetter(Story::target)
	).apply(i, Story::new));
	static final StreamCodec<RegistryFriendlyByteBuf, Story> STREAM_CODEC = StreamCodec.of((buf, s) -> {
		buf.writeVarInt(s.chapter);
		buf.writeVarInt(s.step);
		buf.writeVarInt(s.progress);
		buf.writeBoolean(s.target.isPresent());
		s.target.ifPresent(t -> {
			buf.writeUtf(t.id);
			buf.writeBlockPos(t.pos);
		});
	}, buf -> new Story(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), "", buf.readBoolean() ? Optional.of(new Target(buf.readUtf(), buf.readBlockPos())) : Optional.empty()));

	public @Nullable Chapter now() {
		return StoryBook.chapter(chapter);
	}

	public @Nullable Step what() {
		Chapter now = now();
		return now == null || step >= now.steps().size() ? null : now.steps().get(step);
	}

	Story at(int progress) {
		return new Story(chapter, step, progress, town, target);
	}

	Story towards(@Nullable Target target) {
		return new Story(chapter, step, progress, town, Optional.ofNullable(target));
	}

	/** The next step, or the next chapter after the last one. */
	Story next(String town) {
		Chapter now = now();
		return now == null ? this : step + 1 < now.steps().size() ? new Story(chapter, step + 1, 0, town, Optional.empty()) : new Story(chapter + 1, 0, 0, town, Optional.empty());
	}
}
