package net.livingseasons.people;

import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.VillagerType;

/** Where people come from, and what they are called there. */
public enum Folk {
	/** Log houses, turf roofs and high meadows. */
	NORTH("0011112", "0001223", "2233240", "1224426", "Astrid Ingrid Freya Sigrid Runa Solveig Helga Liv Thora Ylva Signe Tuva Gudrun Eira Dagny Hilda Saga Aila Kaisa Vilja",
		"Leif Sten Arne Halvar Ivar Torben Sverre Einar Gunnar Oddvar Harald Eskil Kare Rune Jorn Vidar Anders Olli Birger Trygve",
		"Holm Fjeld Strand Lund Bjerg Vik Dahl Skog Haugen Sund Nygard Moen Berg Foss Eng Tveit"),
	/** Beams, brick and stone in mild lands. */
	MIDDLE("0111122", "0122334", "0124570", "0137145", "Rose Edith Clara Agnes Martha Beatrice Nell Winifred Elsie Maud Ada Greta Tilda Cecily Hazel Ivy Anneke Lotte Emma Joan",
		"Walter Hugh Oswin Edgar Tobias Albert Conrad Giles Martin Ralph Simon Otto Henrik Piers Alden Emil Bram Jasper Rufus Tom",
		"Miller Ashby Thatcher Field Brook Cooper Hawthorn Barley Fletcher Wells Marsh Carter Oakley Reed Weaver Hill"),
	/** White walls and warm coasts, and the clay towns of dry lands. */
	SOUTH("1122223", "2334455", "0477501", "0133701", "Lucia Elena Carmen Rosa Paola Ines Chiara Marta Nerea Sofia Alba Bianca Pilar Livia Aurora Noemi Rita Dalia Flora Vera",
		"Marco Diego Paolo Luca Andres Mateo Bruno Ramon Enzo Tomas Nico Rafael Sandro Pablo Dario Hugo Leo Cesar Elio Joaquin",
		"Moreno Rossi Vega Serra Costa Marin Olmo Fontana Rios Salas Oliva Campos Molina Conti Torres Luna"),
	/** Courtyards in the desert. */
	DESERT("2223334", "4455555", "0424017", "1121502", "Layla Amira Yasmin Samira Nadia Salma Zahra Farah Rania Leila Huda Dina Mariam Noor Shirin Aisha Jamila Karima Lina Soraya",
		"Karim Omar Tariq Hassan Yusuf Samir Idris Rashid Nabil Jamal Faris Malik Khalil Anwar Zaid Bashir Salim Munir Hakim Ilyas",
		"Haddad Najjar Saab Mansour Darwish Farouk Bakri Hariri Aziz Kattan Nasser Attar Sabbagh Khoury Rahal Zaman"),
	/** Round huts in the grass, and houses on stilts under tall trees. */
	GRASSLAND("3344444", "5555554", "3331676", "0077531", "Amara Zola Nia Imani Ayo Thandi Sanaa Makena Adia Nala Zuri Lindiwe Abeni Kamaria Safiya Eshe Dalila Asha Tisa Nomvula",
		"Kofi Jabari Tendai Kwame Sefu Themba Baraka Chidi Juma Mosi Tau Ekon Desta Zuberi Ade Lekan Simba Bongani Obi Dayo",
		"Mbeki Okoro Diallo Mensah Kamau Banda Moyo Sesay Abara Toure Nkosi Achebe Bello Keita Dube Osei"),
	JAPAN("0011111", "4555555", "1664711", "6660073", "Hana Yuki Sakura Aiko Emi Haruka Kiko Mei Naomi Rin Sora Yui Akane Chiyo Fumiko Kaede Misaki Natsuki Tomoe Umeko",
		"Haru Kenji Takeshi Ren Daichi Hiroshi Kaito Makoto Naoki Riku Shin Taro Yuto Akira Goro Isamu Jiro Kazuo Minoru Satoru",
		"Tanaka Mori Yamada Hayashi Ishikawa Kobayashi Sato Nakamura Ogawa Takeda Fujita Kimura Ueda Matsuda Aoki Hara"),
	CHINA("0111112", "4555555", "1216521", "6603327", "Mei Lan Xiu Ying Hua Jing Fang Li Na Yan Qing Zhen Ping Hong Yue Lian Shu Min Ai Rui",
		"Wei Jun Bo Feng Hao Jian Lei Ming Tao Yong Chen Gang Kai Long Peng Rong Sheng Tian Zhi Xin",
		"Wang Li Zhang Liu Chen Yang Zhao Huang Zhou Wu Xu Sun Zhu Lin Guo He");

	/** Skin and hair as often as they come, by the numbers in {@link Looks}. */
	private final String skins, hairs;
	/** How women and men there wear their hair, by the numbers of {@link Looks#style}. */
	private final String herStyles, hisStyles;
	private final String[] women, men, families;

	Folk(String skins, String hairs, String herStyles, String hisStyles, String women, String men, String families) {
		this.skins = skins;
		this.hairs = hairs;
		this.herStyles = herStyles;
		this.hisStyles = hisStyles;
		this.women = women.split(" ");
		this.men = men.split(" ");
		this.families = families.split(" ");
	}

	String name(boolean woman, RandomSource random) {
		String[] names = woman ? women : men;
		return names[random.nextInt(names.length)];
	}

	String family(RandomSource random) {
		return families[random.nextInt(families.length)];
	}

	int look(boolean woman, RandomSource random) {
		return Looks.of(one(skins, random), one(hairs, random), style(woman, random), random);
	}

	int style(boolean woman, RandomSource random) {
		return one(woman ? herStyles : hisStyles, random);
	}

	private static int one(String from, RandomSource random) {
		return from.charAt(random.nextInt(from.length())) - '0';
	}

	/** For villages that are not ours. */
	static Folk of(Holder<VillagerType> type) {
		return type.is(VillagerType.DESERT) ? DESERT : type.is(VillagerType.SAVANNA) || type.is(VillagerType.JUNGLE) || type.is(VillagerType.SWAMP) ? GRASSLAND
			: type.is(VillagerType.SNOW) || type.is(VillagerType.TAIGA) ? NORTH : MIDDLE;
	}
}
