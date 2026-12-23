package me.whereareiam.semantica.format.adventure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinecraftLocalesTest {
	// The languages of Minecraft 1.21.1 and 26.4.1, which have the same: the files minecraft/lang/<code>.json of the
	// game's asset index, and en_us, which is in the game's jar.
	private static final List<String> CODES = List.of("""
			af_za ar_sa ast_es az_az ba_ru bar be_by be_latn bg_bg br_fr brb bs_ba ca_es cbk_zam cs_cz cv_cu
			cy_gb da_dk de_at de_ch de_de el_gr en_au en_ca en_gb en_nz en_pt en_ud en_us enp enws eo_uy es_ar
			es_cl es_ec es_es es_mx es_uy es_ve esan et_ee eu_es fa_ir fi_fi fil_ph fo_fo fr_ca fr_ch fr_fr
			fra_de fur_it fy_nl ga_ie gd_gb gl_es go_fr got_de hal_ua haw_us he_il hi_in hn_no hr_hr hu_hu hy_am
			id_id ig_ng io_en is_is isv it_it ja_jp jbo_en jv_id ka_ge kk_kz kn_in ko_kr ksh kw_gb ky_kg la_la
			lb_lu li_li lmo lo_la lol_us lt_lt lv_lv lzh mk_mk mn_mn ms_my mt_mt nah nds_de nl_be nl_nl nn_no
			no_no oc_fr ovd pl_pl pls pt_br pt_pt qcb_es qid qya_aa ro_ro rpr ru_ru ry_ua sah_sah se_no sk_sk
			sl_si so_so sq_al sr_cs sr_sp sv_se sxu szl ta_in th_th tl_ph tlh_aa tok tr_tr tt_ru tzo_mx uk_ua
			uz_uz val_es vec_it vi_vn vp_vl vro yi_de yo_ng zh_cn zh_hk zh_tw zlm_arab
			""".strip().split("\\s+"));

	// The codes whose second part a locale has no place for.
	private static final Map<String, String> LANGUAGE_ALONE = Map.of("cbk_zam", "cbk", "sah_sah", "sah");

	private static List<String> codes() {
		return CODES;
	}

	@Test
	void knowsEveryLanguageOfTheGame() {
		assertEquals(145, CODES.stream().distinct().count());
	}

	@ParameterizedTest
	@MethodSource("codes")
	void readsEveryCodeOfTheGameAndWritesItBack(String code) {
		Locale locale = MinecraftLocales.toLocale(code);

		assertEquals(code.split("_")[0], locale.getLanguage());
		assertEquals(LANGUAGE_ALONE.getOrDefault(code, code), MinecraftLocales.toCode(locale));
	}

	@ParameterizedTest
	@CsvSource({
			"en_us, en-US", "pt_br, pt-BR", "lzh, lzh", "enws, enws", "es_419, es-419",
			"be_latn, be-Latn", "zlm_arab, zlm-Arab",
			"cbk_zam, cbk", "sah_sah, sah",
			"PT-br, pt-BR", "BE-LATN, be-Latn"
	})
	void readsTheSecondPartByItsForm(String code, String tag) {
		assertEquals(Locale.forLanguageTag(tag), MinecraftLocales.toLocale(code));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "!!", "e", "_us", "_latn", "en_!!", "en_u", "en_latin", "en_us_x", "be_la1n", "not a code"})
	void readsTextThatIsNoCodeAsTheRootLocale(String text) {
		assertEquals(Locale.ROOT, MinecraftLocales.toLocale(text));
	}

	@ParameterizedTest
	@CsvSource({"de, de", "sr-Latn, sr_latn", "zh-Hant-TW, zh_tw"})
	void writesTheRegionBeforeTheScript(String tag, String code) {
		assertEquals(code, MinecraftLocales.toCode(Locale.forLanguageTag(tag)));
	}
}
