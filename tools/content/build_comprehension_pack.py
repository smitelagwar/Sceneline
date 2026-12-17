#!/usr/bin/env python3
"""
Builds and validates SceneLine's curated multi-sentence Cinema Listening Comprehension dataset
(`app/src/main/assets/seed/comprehension_challenges.v1.json`) for the `Sahne Testi` mode.

Every single challenge in this pack:
- Uses a live-verified embeddable YouTube official movie, TV series, or animation clip
  (`previewPlayabilityStatus == OK` for `https://com.aistudio.sceneline.kxmrqv` + `oEmbed HTTP 200`).
- Contains 2 to 5 continuous spoken English sentences (~8-28s) anchored to verified SRT timestamps,
  paired with natural idiomatic Turkish subtitles (`textTr`).
- Includes 3 carefully crafted Turkish comprehension options (`correctOptionId` + 2 subtle,
  scene-grounded distractors) so users genuinely test full-passage listening comprehension.
"""

from __future__ import annotations

import concurrent.futures
import json
import re
import sys
import urllib.request
from pathlib import Path

from comprehension_english_options import ENGLISH_DISTRACTORS

ROOT = Path(__file__).resolve().parents[2]
OUT_JSON = ROOT / "app/src/main/assets/seed/comprehension_challenges.v1.json"
VERIFIED_DATE = "2026-12-17"
VIDEO_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")
TURKISH_CHAR_RE = re.compile(r"[çğışöüÇĞİŞÖÜ]")

# Format of each entry:
# dict with:
#   challengeId, videoId, franchise, sceneTitleTr, category ("MOVIE"|"SERIES"|"ANIMATION"),
#   cefrLevel ("A2"|"B1"|"B2"|"C1"), accent, startSeconds, endSeconds,
#   keyExpressionEn, keyExpressionTr, explanationTr,
#   cues: [(startMs, endMs, textEn, textTr), ...]
#   correctTr: exact Turkish comprehension of the full 2-5 sentence spoken passage
#   distractorsTr: [smart_distractor_1, smart_distractor_2]
CHALLENGES: list[dict] = [{'challengeId': 'cmp_hp_leviosa',
  'videoId': 'Qgr4dcsY-60',
  'franchise': 'Harry Potter',
  'sceneTitleTr': 'Leviosa Telaffuzu',
  'category': 'MOVIE',
  'cefrLevel': 'A2',
  'accent': 'EN-GB',
  'startSeconds': 4,
  'endSeconds': 19,
  'keyExpressionEn': "take someone's eye out",
  'keyExpressionTr': 'birinin gözünü çıkarmak',
  'explanationTr': "'Besides' ('üstelik') ve 'if you're so clever' ('madem o kadar akıllısın') ifadeleri diyalogdaki "
                   'tatlı atışmayı kuruyor.',
  'cues': [(4000,
            8000,
            "Stop, stop, stop. You're going to take someone's eye out.",
            'Dur, dur, dur. Birinin gözünü çıkaracaksın.'),
           (8000,
            14800,
            "Besides, you're saying it wrong. It's Levi-o-sa, not Levio-saa.",
            'Üstelik yanlış söylüyorsun. Levio-saa değil, Levi-o-sa.'),
           (15000,
            18400,
            "You do it then, if you're so clever. Go on, go on!",
            'Madem o kadar akıllısın, o zaman sen yap. Hadi, devam et!')],
  'correctTr': "Hermione büyüyü yanlış söylediği için Ron'u uyarır; Ron da akıllıysa kendisinin yapmasını ister.",
  'distractorsTr': ["Hermione, Ron'un büyüyü doğru söylediğini ama asasını çok yavaş salladığını belirtir; Ron da "
                    'dersten hemen çıkmak ister.',
                    "Ron, Hermione'nin telaffuzunu düzeltip büyüyü kendi gösterir; Hermione ise profesörden yardım "
                    'ister.']},
 {'challengeId': 'cmp_bttf2_roads',
  'videoId': 'fCjsUxbNmIs',
  'franchise': 'Back to the Future Part II',
  'sceneTitleTr': 'Gideceğimiz Yerde Yola İhtiyaç Yok',
  'category': 'MOVIE',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 94,
  'endSeconds': 115,
  'keyExpressionEn': 'turn out fine',
  'keyExpressionTr': 'sonunda iyi olmak / sorunsuz çıkmak',
  'explanationTr': "'Turn out fine' ('sonunda iyi olmak') ve 'get up to 88' ('88 hıza ulaşmak') zaman yolculuğu "
                   'sahnesinin ana akışını verir.',
  'cues': [(94000,
            98000,
            'Oh, no, no, no. You and Jennifer both turn out fine.',
            'Ah, hayır, hayır. Sen de Jennifer da gayet iyi oluyorsunuz.'),
           (98000,
            102200,
            "It's your kids, Marty. Something's got to be done about your kids.",
            'Mesele çocuklarınız, Marty. Çocuklarınızla ilgili bir şeyler yapılmalı.'),
           (106000,
            110000,
            "Hey, Doc, you better back up. We don't have enough road to get up to 88.",
            "Hey Doktor, geri çıksan iyi olur. 88'e ulaşacak kadar yolumuz yok."),
           (110000,
            114500,
            "Roads? Where we're going, we don't need roads.",
            'Yol mu? Gideceğimiz yerde yola ihtiyacımız yok.')],
  'correctTr': 'Doktor çocuklarla ilgili sorun olduğunu söyler; Marty yol kısa deyince Doktor yola gerek olmadığını '
               'belirtir.',
  'distractorsTr': ["Doktor, Marty ve Jennifer'ın gelecekte ayrılacağını anlatır; Marty ise yakıtı bittiği için eve "
                    'geri dönmeyi önerir.',
                    'Doktor çocukların geleceğe gittiğini haber verir; Marty de 88 hızına çıkmak için geniş bir otoyol '
                    'arar.']},
 {'challengeId': 'cmp_bttf_gigawatts',
  'videoId': 'f-77xulkB_U',
  'franchise': 'Back to the Future',
  'sceneTitleTr': '1.21 Gigavat Elektrik',
  'category': 'MOVIE',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 13,
  'endSeconds': 26,
  'keyExpressionEn': 'what on earth',
  'keyExpressionTr': 'yeryüzünde ne / Allah aşkına bu ne',
  'explanationTr': "'What on earth...?' şaşkınlığı güçlendirir; 'radiation suit' (radyasyon kıyafeti) ve 'fallout' "
                   '(nükleer serpinti) bilim kurgu bağlamı kurar.',
  'cues': [(13000, 15000, "Thank God I've still got my hair!", 'Çok şükür hâlâ saçlarım duruyor!'),
           (15000, 17000, "What on earth is this thing I'm wearing?", 'Üstümde giydiğim bu şey de neyin nesi?'),
           (17000, 19200, 'Well, this is a radiation suit.', 'Şey, bu bir radyasyon kıyafeti.'),
           (19200,
            25000,
            'Radiation suit? Of course. Because of all the fallout from the atomic wars.',
            'Radyasyon kıyafeti mi? Elbette. Atom savaşlarının serpintisi yüzünden.')],
  'correctTr': 'Doktor saçlarının durmasına sevinip kıyafetini sorar; radyasyon giysisi olduğunu duyunca atom '
               'savaşlarına bağlar.',
  'distractorsTr': ['Doktor gelecekte saçlarını kaybettiğini görüp üzülür; üzerindeki astronot giysisini de uzay '
                    'yolculuğu için sanır.',
                    'Marty radyasyon kıyafetinin bozulduğunu haber verir; Doktor ise gelecekte artık hiç savaş '
                    'kalmadığını duyup rahatlar.']},
 {'challengeId': 'cmp_lotr_balrog',
  'videoId': '1tNWTJxLMXs',
  'franchise': 'The Lord of the Rings',
  'sceneTitleTr': 'Khazad-dûm Köprüsü: Geçemezsin!',
  'category': 'MOVIE',
  'cefrLevel': 'B2',
  'accent': 'EN-GB',
  'startSeconds': 50,
  'endSeconds': 69,
  'keyExpressionEn': 'will not avail you',
  'keyExpressionTr': 'sana fayda etmeyecek',
  'explanationTr': "'Avail' ('işe yaramak, fayda etmek') ve 'shall not' (kesin, buyurgan yasak) epik İngilizce "
                   'üslubunun güçlü örnekleridir.',
  'cues': [(50000, 52000, 'You cannot pass!', 'Geçemezsin!'),
           (54000,
            62000,
            'I am a servant of the Secret Fire, wielder of the flame of Anor.',
            "Ben Gizli Ateş'in hizmetkârı, Anor alevinin taşıyıcısıyım."),
           (63000,
            67500,
            'The dark fire will not avail you, flame of Udûn!',
            'Karanlık ateş sana fayda etmeyecek, Udûn alevi!')],
  'correctTr': "Gandalf düşmanın geçemeyeceğini ilan edip Gizli Ateş'in hizmetkârı olduğunu, karanlık ateşin fayda "
               'etmeyeceğini söyler.',
  'distractorsTr': ['Gandalf köprüde ateşkes teklif ederek düşmana yolu açacağını ve bunun karşılığında yüzüğü teslim '
                    'etmeyi düşündüğünü söyler.',
                    'Gandalf kendi ateşinin tamamen söndüğünü fark eder ve arkadaşlarına karanlık gölgenin arkasına '
                    'saklanmalarını emreder.']},
 {'challengeId': 'cmp_matrix_red_dress',
  'videoId': 'kZCS3VMgCaA',
  'franchise': 'The Matrix',
  'sceneTitleTr': 'Sisteme Bağımlı Zihinler',
  'category': 'MOVIE',
  'cefrLevel': 'C1',
  'accent': 'EN-US',
  'startSeconds': 33,
  'endSeconds': 56,
  'keyExpressionEn': 'hopelessly dependent on',
  'keyExpressionTr': 'umutsuzca bağımlı olmak',
  'explanationTr': "'Unplugged' ('sistemden koparılmış') ve 'hopelessly dependent' ('umutsuzca bağımlı') ifadeleri "
                   "Morpheus'un sistem eleştirisini özetler.",
  'cues': [(33000,
            39920,
            'You have to understand, most of these people are not ready to be unplugged.',
            'Anlaman gerek, bu insanların çoğu sistemden koparılmaya hazır değil.'),
           (39920,
            46280,
            'And many of them are so inert, so hopelessly dependent on the system, that they will fight to protect it.',
            'Ve birçoğu öylesine uyuşuk, sisteme öylesine umutsuzca bağımlı ki onu korumak için savaşırlar.'),
           (46280,
            52640,
            'Are you listening to me, Neo? Or were you looking at the woman in the red dress?',
            'Beni dinliyor musun Neo? Yoksa kırmızı elbiseli kadına mı bakıyordun?'),
           (52640, 54800, 'I was. — Look again.', 'Ona bakıyordum. — Tekrar bak.')],
  'correctTr': "Morpheus insanların sisteme bağımlı olup onu koruyacağını anlatırken Neo'nun kırmızı elbiseli kadına "
               'baktığını yakalar.',
  'distractorsTr': ["Morpheus şehirdeki herkesin uyanıp sisteme karşı savaşacağını anlatır ve Neo'dan kırmızı elbiseli "
                    'kadını izlemesini ister.',
                    "Neo, Morpheus'u dikkatle dinlediğini ve kırmızı elbiseli kadını görmediğini söyler; Morpheus "
                    'eğitimi bitirir.']},
 {'challengeId': 'cmp_zorro_circle',
  'videoId': 'Du8HRf6pRVY',
  'franchise': 'The Mask of Zorro',
  'sceneTitleTr': 'Ustanın Eğitim Çemberi',
  'category': 'MOVIE',
  'cefrLevel': 'B2',
  'accent': 'EN-GB',
  'startSeconds': 15,
  'endSeconds': 35,
  'keyExpressionEn': 'until I tell you otherwise',
  'keyExpressionTr': 'aksini söyleyene kadar',
  'explanationTr': "'Until I tell you otherwise' ('ben aksini söyleyene kadar') hem iş hayatında hem de günlük "
                   'konuşmada çok sık kullanılan net bir kalıptır.',
  'cues': [(15000,
            19000,
            "This is called a training circle, the master's wheel.",
            'Buna eğitim çemberi, ustanın çarkı denir.'),
           (19000,
            23000,
            'This circle will be your world, your whole life.',
            'Bu çember senin dünyan, tüm hayatın olacak.'),
           (23000,
            27000,
            'Until I tell you otherwise, there is nothing outside of it.',
            'Ben aksini söyleyene kadar, bunun dışında hiçbir şey yok.'),
           (31000,
            34000,
            'Captain Love does not exist until I say he exists.',
            'Ben var diyene kadar Yüzbaşı Love diye biri yok.')],
  'correctTr': 'Usta, eğitim çemberinin onun tüm dünyası olacağını ve kendisi aksini söyleyene dek dışarıda hiçbir şey '
               'olmadığını söyler.',
  'distractorsTr': ["Usta, çemberin dışına çıkıp Yüzbaşı Love'ı hemen bulması gerektiğini, aksi hâlde tüm kılıç "
                    'eğitiminin yarım kalacağını söyler.',
                    'Usta eğitim çemberinin kısa bir ısınma olduğunu ve dışarıdaki dünyayı aklından çıkarmamasını '
                    'öğütler.']},
 {'challengeId': 'cmp_princess_bride_colossus',
  'videoId': 'D9MS2y2YU_o',
  'franchise': 'The Princess Bride',
  'sceneTitleTr': 'İşi Tehlikede Olan Dev',
  'category': 'MOVIE',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 34,
  'endSeconds': 59,
  'keyExpressionEn': 'your job is at stake',
  'keyExpressionTr': 'işin tehlikede',
  'explanationTr': "'Gaining on us' ('bize yetişiyor') ve 'at stake' ('tehlikede, riske girmiş') gerilimli sahnelerde "
                   'sık duyulan kalıplardır.',
  'cues': [(34000, 37000, 'Faster! — I thought I was going faster.', 'Daha hızlı! — Daha hızlı gittiğimi sanıyordum.'),
           (37000,
            42000,
            'You were supposed to be this colossus, this great legendary thing, and yet he gains.',
            'Sözde efsanevi bir dev olacaktın ama yine de bize yetişiyor.'),
           (42000,
            46000,
            "Well, I'm carrying three people, and he's got only himself.",
            'Ama ben üç kişi taşıyorum, o ise sadece kendisini.'),
           (46000,
            50000,
            "I do not accept excuses. I'm just going to have to find myself a new giant, that's all.",
            'Bahane kabul etmiyorum. Kendime yeni bir dev bulmam gerekecek, o kadar.'),
           (50000,
            58000,
            "Don't say that, Vizzini, please. — Did I make it clear that your job is at stake?",
            'Öyle deme Vizzini, lütfen. — İşinin tehlikede olduğunu açıkça belirttim mi?')],
  'correctTr': 'Vizzini, devin yeterince hızlı tırmanamadığından yakınıp bahaneleri reddeder ve işinin tehlikede '
               'olduğunu vurgular.',
  'distractorsTr': ['Vizzini, devin üç kişiyi birden taşıdığı için yorulduğunu anlayışla karşılar ve kayalıkta mola '
                    'vermelerine izin verir.',
                    'Dev, artık bu işte çalışmak istemediğini söyleyip ipte durur; Vizzini ise devam etmesi için ona '
                    'yalvarır.']},
 {'challengeId': 'cmp_spiderman_drivers_test',
  'videoId': 'X1v0wqLazk0',
  'franchise': 'Spider-Man: Homecoming',
  'sceneTitleTr': "Ehliyet Sınavı ve Tony'nin Arabası",
  'category': 'MOVIE',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 24,
  'endSeconds': 43,
  'keyExpressionEn': 'lose five points for that',
  'keyExpressionTr': 'bunun yüzünden beş puan kaybetmek',
  'explanationTr': "'Sweet ride' ('harika araba') günlük Amerikan argosudur; 'nine and three' ise direksiyonda saat 9 "
                   've 3 tutuşunu ifade eder.',
  'cues': [(24880, 27400, 'Sweet ride for a fifteen-year-old kid.', 'On beş yaşında bir çocuk için harika araba.'),
           (27920,
            32200,
            "It's actually my friend Tony's. It's a prototype. — We should all have a friend named Tony.",
            "Aslında arkadaşım Tony'nin. Bir prototip. — Hepimizin Tony adında bir arkadaşı olmalı."),
           (34120, 36200, 'Put your hands at nine and three.', 'Ellerini dokuz ve üç konumuna koy.'),
           (36880,
            41700,
            "I thought it was ten and two. — It was ten and two, but now it's nine and three. You're going to lose "
            'five points for that.',
            'On ve iki sanıyordum. — Eskiden on ve ikiydi ama artık dokuz ve üç. Bunun için beş puan kaybedeceksin.')],
  'correctTr': "Görevli on beş yaşındaki Peter'ın Tony'nin prototipini sürmesine şaşırır ve yanlış tutuş yüzünden beş "
               'puan kırar.',
  'distractorsTr': ["Görevli arabanın bir prototip olduğunu duyunca sınavı anında iptal eder ve Peter'dan kendi "
                    'aracıyla gelmesini ister.',
                    "Peter direksiyonu doğru tuttuğu için fazladan beş puan kazanır ve arabasını veren Tony'ye "
                    'teşekkür eder.']},
 {'challengeId': 'cmp_pirates_black_pearl',
  'videoId': 'ebw0-MzYvaM',
  'franchise': 'Pirates of the Caribbean',
  'sceneTitleTr': 'Siyah İnci Efsanesi',
  'category': 'MOVIE',
  'cefrLevel': 'B2',
  'accent': 'EN-GB',
  'startSeconds': 21,
  'endSeconds': 40,
  'keyExpressionEn': 'never leaves any survivors',
  'keyExpressionTr': 'asla sağ kalan bırakmaz',
  'explanationTr': "'Preying on' ('avlamak, saldırmak') ve 'I wonder' ('merak ediyorum doğrusu') Jack Sparrow'un "
                   'alaycı mantık yürütmesini taşır.',
  'cues': [(23000, 27000, "The Black Pearl? — It's the Pearl.", 'Siyah İnci mi? — O, İnci.'),
           (27000,
            32000,
            "I've heard stories. She's been preying on ships and settlements for near ten years.",
            'Hikâyelerini duydum. Neredeyse on yıldır gemilere ve yerleşimlere saldırıyor.'),
           (33000, 35000, 'Never leaves any survivors.', 'Asla sağ kalan bırakmaz.'),
           (35000,
            39200,
            'No survivors? Then where do the stories come from, I wonder?',
            'Sağ kalan yok mu? O hâlde bu hikâyeler nereden çıkıyor, merak ediyorum doğrusu?')],
  'correctTr': "Siyah İnci'nin on yıldır saldırıp sağ kalan bırakmadığı anlatılır; bunun üzerine hikâyelerin nereden "
               'çıktığı sorgulanır.',
  'distractorsTr': ["Siyah İnci'nin on yıl önce fırtınada battığı ve kurtulan tek denizcinin bu efsaneleri her limanda "
                    'anlattığı konuşulur.',
                    "Konuşmacı, Siyah İnci'ye saldıran gemilerin mürettebatı esir alıp sonradan serbest bıraktığını "
                    'iddia eder.']},
 {'challengeId': 'cmp_spiderman3_specimen',
  'videoId': 'rDGRAHBojWE',
  'franchise': 'Spider-Man 3',
  'sceneTitleTr': 'Tehlikeli Meteor Örneği',
  'category': 'MOVIE',
  'cefrLevel': 'B2',
  'accent': 'EN-US',
  'startSeconds': 24,
  'endSeconds': 40,
  'keyExpressionEn': 'amplifies characteristics',
  'keyExpressionTr': 'özellikleri şiddetlendirir / büyütür',
  'explanationTr': "'Amplify' ('güçlendirmek, artırmak') ve 'host' ('konak, taşıyıcı') bilim ve günlük konuşmada "
                   'önemli akademik/B2 kelimelerdir.',
  'cues': [(26000, 29000, 'It amplifies characteristics of its host.', 'Taşıyıcısının özelliklerini şiddetlendiriyor.'),
           (29000, 31000, 'Hey, give me another cookie.', 'Hey, bana bir kurabiye daha ver.'),
           (31000, 33000, 'Especially aggression.', 'Özellikle de saldırganlığı.'),
           (35000,
            39200,
            "This could be dangerous. Peter, you didn't keep any, did you?",
            'Bu tehlikeli olabilir. Peter, elinde hiç tutmadın, değil mi?')],
  'correctTr': "Dr. Connors örneğin saldırganlığı artırıp tehlike yaratabileceğini söyler ve Peter'a elinde tutup "
               'tutmadığını sorar.',
  'distractorsTr': ["Dr. Connors meteor örneğinin tamamen zararsız çıktığını söyler ve Peter'dan laboratuvara biraz "
                    'daha getirmesini ister.',
                    'Peter örneği çöpe attığını itiraf edince Dr. Connors araştırmanın yarım kaldığına çok üzülür.']},
 {'challengeId': 'cmp_moneyball_billy_beane',
  'videoId': 'vyvu1nWjOlI',
  'franchise': 'Moneyball',
  'sceneTitleTr': 'Kapının Önündeki Telefon',
  'category': 'MOVIE',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 29,
  'endSeconds': 47,
  'keyExpressionEn': 'out front',
  'keyExpressionTr': 'ön kapıda / dışarıda ön tarafta',
  'explanationTr': "'Let us in' ('bizi içeri al') ve 'we're out front' ('ön kapıdayız') günlük telefon görüşmelerinde "
                   'çok sık geçer.',
  'cues': [(30000,
            34200,
            "Scott? — Yes? — It's Billy Beane of the Oakland A's.",
            "Scott? — Evet? — Ben Oakland A's'ten Billy Beane."),
           (35000, 38000, 'Can we talk? — Uh, yeah.', 'Konuşabilir miyiz? — Şey, evet.'),
           (38000, 42000, 'You want to let us in? — Pardon me?', 'Bizi içeri almak ister misin? — Efendim?'),
           (42000, 46000, "We're out front. — What?", 'Ön kapıdayız. — Ne?')],
  'correctTr': "Billy Beane, Scott'ı arayıp konuşmak istediğini söyler; zaten evin ön kapısında olduklarını deyince "
               'Scott şaşırır.',
  'distractorsTr': ["Scott, Billy Beane'i arayıp stadyumun önünde beklediğini ve içeri girip görüşmek istediğini "
                    'söyler.',
                    "Billy Beane, Scott'la telefonda görüşmeyi reddeder ve gelecek hafta kulüp ofisine bizzat "
                    'gelmesini talep eder.']},
 {'challengeId': 'cmp_lotr_theoden',
  'videoId': 'm_mPE9gcQJo',
  'franchise': 'The Lord of the Rings',
  'sceneTitleTr': 'Rohan Salonu ve Saruman',
  'category': 'MOVIE',
  'cefrLevel': 'C1',
  'accent': 'EN-GB',
  'startSeconds': 25,
  'endSeconds': 57,
  'keyExpressionEn': 'of late',
  'keyExpressionTr': 'son zamanlarda',
  'explanationTr': "'Of late' ('son zamanlarda') ve 'courtesy' ('nezaket') resmî/edebî İngilizcede üst düzey bir tını "
                   'yaratır.',
  'cues': [(25000,
            32200,
            'The courtesy of your hall is somewhat lessened of late, Théoden King.',
            'Son zamanlarda salonunun nezaketi biraz azalmış, Kral Théoden.'),
           (33000, 34500, "He's not welcome.", 'Hoş karşılanmıyor.'),
           (36000,
            45000,
            'Why should I welcome you, Gandalf Stormcrow?',
            'Seni neden hoş karşılayayım, Gandalf Fırtınakargası?'),
           (49000,
            56200,
            'Late is the hour in which this conjurer chooses to appear.',
            'Bu büyücünün ortaya çıkmayı seçtiği saat epey geç.')],
  'correctTr': 'Gandalf salonun nezaketinin azaldığını söyler; danışman onu istemez, Kral Théoden de neden '
               'karşılayacağını sorar.',
  'distractorsTr': ["Kral Théoden, Gandalf'ı büyük bir sıcaklıkla karşılayıp salonun kapılarını açar ve danışmanını "
                    'hemen dışarı çıkarır.',
                    "Gandalf saraya geç kaldığı için özür diler ve Kral Théoden'den hemen tüm ordusunu toplamasını "
                    'ister.']},
 {'challengeId': 'cmp_bttf2_take_for_a_spin',
  'videoId': 'fCjsUxbNmIs',
  'franchise': 'Back to the Future Part II',
  'sceneTitleTr': 'Yeni Kamyonetle Gezinti',
  'category': 'MOVIE',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 76,
  'endSeconds': 93,
  'keyExpressionEn': 'take ... for a spin',
  'keyExpressionTr': '(bir aracı) denemek için kısa bir tura çıkmak',
  'explanationTr': "'Take it for a spin' ('kısa bir deneme turuna çıkmak') ve 'bring her along' ('onu da yanında "
                   "getir') çok doğal günlük deyimlerdir.",
  'cues': [(76000,
            80000,
            'Get in the car. — No, no, no, Doc, I just got here.',
            'Arabaya bin. — Hayır, hayır Doktor, daha yeni geldim.'),
           (80000,
            84000,
            "Okay, Jennifer's here. We're going to take the new truck for a spin.",
            'Bak, Jennifer burada. Yeni kamyonetle bir tura çıkacağız.'),
           (84000,
            88000,
            'Well, bring her along. This concerns her, too.',
            'Öyleyse onu da getir. Bu onu da ilgilendiriyor.'),
           (88000,
            92000,
            'Wait a minute, Doc. What are you talking about? What happens to us in the future?',
            'Bir dakika Doktor. Neden bahsediyorsun? Gelecekte bize ne oluyor?')],
  'correctTr': "Marty yeni kamyonetle Jennifer'la tura çıkacağı için gelmek istemez; Doktor konunun onu da "
               'ilgilendirdiğini söyleyip çağırır.',
  'distractorsTr': ["Marty, Jennifer'ı evde bırakıp Doktor'la yeni kamyoneti test etmek için şehir dışına çıkmak "
                    'istediğini söyler.',
                    "Doktor, Jennifer'ın bu yolculuğa katılmaması gerektiğini çünkü sorunun yalnızca Marty'yi "
                    'ilgilendirdiğini vurgular.']},
 {'challengeId': 'cmp_matrix_sentient_programs',
  'videoId': 'kZCS3VMgCaA',
  'franchise': 'The Matrix',
  'sceneTitleTr': 'Ajanlar Kimdir?',
  'category': 'MOVIE',
  'cefrLevel': 'C1',
  'accent': 'EN-US',
  'startSeconds': 66,
  'endSeconds': 96,
  'keyExpressionEn': 'potentially',
  'keyExpressionTr': 'potansiyel olarak / her an olabilir',
  'explanationTr': "'Hardwired' ('doğrudan bağlı') ve 'everyone and no one' ('hem herkes hem hiç kimse') zıtlığı "
                   'Ajanların doğasını tanımlar.',
  'cues': [(66440,
            73840,
            "It's another training program designed to teach you one thing: if you are not one of us, you are one of "
            'them.',
            'Bu sana tek bir şeyi öğretmek için tasarlanmış başka bir eğitim programı: bizden değilsen, onlardansın.'),
           (74840,
            82040,
            'Sentient programs. They can move in and out of any software still hardwired to their system.',
            'Bilinçli programlar. Sistemlerine hâlâ bağlı olan herhangi bir yazılıma girip çıkabilirler.'),
           (82040,
            90640,
            "That means that anyone we haven't unplugged is potentially an agent.",
            'Bu da sistemden koparmadığımız herkesin potansiyel bir ajan olduğu anlamına gelir.'),
           (90640,
            94640,
            'Inside the Matrix, they are everyone, and they are no one.',
            "Matrix'in içinde onlar hem herkestir hem de hiç kimse.")],
  'correctTr': 'Morpheus, Ajanların sisteme bağlı yazılımlara girebilen bilinçli programlar olduğunu ve koparılmamış '
               'herkesin ajan olabileceğini söyler.',
  'distractorsTr': ['Morpheus, Ajanların yalnızca belirli binalarda görünebildiğini ve sistemden koparılmış insanların '
                    'da kolayca ajan olabileceğini açıklar.',
                    'Morpheus, bu eğitim programının Ajanları sisteme bağlamak için yazıldığını ve artık kimsenin '
                    'tehlikede olmadığını belirtir.']},
 {'challengeId': 'cmp_office_bears_beets',
  'videoId': 'l6EZ1lYYmXg',
  'franchise': 'The Office',
  'sceneTitleTr': 'Hangi Ayı Türü En İyisidir?',
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 0,
  'endSeconds': 18,
  'keyExpressionEn': "that's debatable",
  'keyExpressionTr': 'bu tartışılır',
  'explanationTr': "'That's debatable' ('bu tartışılır') ve 'two schools of thought' ('iki farklı görüş/ekol') "
                   'İngilizce tartışmalarda harika kalıplardır.',
  'cues': [(0, 4000, 'Question. What kind of bear is best?', 'Soru. Hangi ayı türü en iyisidir?'),
           (4000, 6000, "That's a ridiculous question.", 'Bu saçma bir soru.'),
           (6000, 8000, 'False. Black bear.', 'Yanlış. Siyah ayı.'),
           (8000,
            11000,
            "Well, that's debatable. There are basically two schools of thought.",
            'Aslında bu tartışılır. Temelde iki farklı görüş var.'),
           (11000,
            17000,
            'Fact. Bears eat beets. Bears. Beets. Battlestar Galactica.',
            'Gerçek. Ayılar pancar yer. Ayılar. Pancar. Battlestar Galactica.')],
  'correctTr': "Jim, Dwight'ı taklit ederek en iyi ayı türünü sorar; siyah ayıyı seçip Dwight'ın itirazını pancar "
               'sözleriyle keser.',
  'distractorsTr': ["Dwight, Jim'e ayıların beslenme alışkanlıkları üzerine bir sunum yapar ve Jim de her noktada "
                    "Dwight'a hak verir.",
                    'Jim, siyah ayıların hiç pancar yemediğini kanıtlamaya çalışır; Dwight da bu soruyu çok '
                    'beğendiğini söyler.']},
 {'challengeId': 'cmp_friends_high_school_crush',
  'videoId': '5EuqYVGz_ow',
  'franchise': 'Friends',
  'sceneTitleTr': "Ross'un Lise İtirafı",
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 23,
  'endSeconds': 40,
  'keyExpressionEn': 'had a major crush on',
  'keyExpressionTr': 'birine fena hâlde âşık olmak / tutulmak',
  'explanationTr': "'Have a crush on someone' ('birinden hoşlanmak') ve 'I always figured...' ('ben hep ... sanırdım') "
                   'günlük Amerikan İngilizcesinin temel taşlarıdır.',
  'cues': [(23100,
            28900,
            "You know, you probably didn't know this, but back in high school, I had a major crush on you.",
            'Biliyor musun, muhtemelen bunu bilmiyordun ama lisedeyken sana fena hâlde âşıktım.'),
           (29400, 32400, 'I knew. — You did? Oh.', 'Biliyordum. — Biliyor muydun? Ah.'),
           (33700,
            37400,
            "I always figured you just thought I was Monica's geeky older brother.",
            "Ben hep beni sadece Monica'nın inek ağabeyi sandığını düşünürdüm."),
           (37400, 39200, 'I did. — Oh.', 'Öyle sanıyordum. — Ah.')],
  'correctTr': "Ross lisede Rachel'a fena hâlde âşık olduğunu itiraf eder; Rachel bunu zaten bildiğini ve onu inek "
               'ağabey sandığını onaylar.',
  'distractorsTr': ["Rachel, Ross'un lisede kendisinden hoşlandığını ilk kez duyunca şaşırır ve kendisinin de ona âşık "
                    'olduğunu söyler.',
                    "Ross lisede Monica'nın arkadaşlarıyla anlaşamadığını itiraf eder; Rachel ise o dönemi hiç "
                    'hatırlamadığını söyler.']},
 {'challengeId': 'cmp_friends_rachel_dad',
  'videoId': 't_0aE0VBJzQ',
  'franchise': 'Friends',
  'sceneTitleTr': 'Sürpriz Doğum Günü Baskını',
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 5,
  'endSeconds': 28,
  'keyExpressionEn': 'drop by / pass along',
  'keyExpressionTr': 'uğramak / (mesajı) iletmek',
  'explanationTr': "'Drop by' ('kısaca uğramak') ve 'pass along the message' ('mesajı iletmek') çok sık kullanılan "
                   'phrasal verb çiftleridir.',
  'cues': [(5000,
            10000,
            "What are you doing here? — What, a father can't drop by to see his daughter on her birthday?",
            'Burada ne işiniz var? — Ne yani, bir baba doğum gününde kızını görmeye uğrayamaz mı?'),
           (10000,
            16000,
            "Oh, no, no, the father can. But since I am the roommate, I can tell you that she's not here,",
            'Ah, hayır, baba uğrayabilir. Ama ev arkadaşı olduğum için onun burada olmadığını söyleyebilirim,'),
           (16000,
            19000,
            "and I'll pass along the message, okay? So, buh-bye.",
            've mesajınızı iletirim, tamam mı? Hadi hoşça kalın.'),
           (20000,
            27000,
            "You're having a party! — No, no, not a party. Just a surprise gathering of some people together.",
            'Parti veriyorsunuz! — Hayır, hayır, parti değil. Sadece birkaç kişinin bir araya geldiği sürpriz bir '
            'buluşma.')],
  'correctTr': "Rachel'ın babası doğum gününde uğrar; ev arkadaşı onun evde olmadığını söyleyip göndermeye çalışsa da "
               'baba partiyi anlar.',
  'distractorsTr': ["Rachel'ın babası doğum günü partisine önceden davetli olarak gelir ve ev arkadaşından Rachel'ı "
                    'hemen kapıya çağırmasını ister.',
                    'Ev arkadaşı babayı içeri davet eder ama baba kalabalığı sevmediği için yalnızca mesaj bırakıp '
                    'gider.']},
 {'challengeId': 'cmp_got_cersei_tywin',
  'videoId': '_W27o1nOlxY',
  'franchise': 'Game of Thrones',
  'sceneTitleTr': "Cersei'nin Miras Talebi",
  'category': 'SERIES',
  'cefrLevel': 'C1',
  'accent': 'EN-GB',
  'startSeconds': 22,
  'endSeconds': 38,
  'keyExpressionEn': 'did it ever occur to you',
  'keyExpressionTr': 'hiç aklına geldi mi',
  'explanationTr': "'Did it ever occur to you that...?' ('... hiç aklına geldi mi?') sitem veya güçlü vurgu içeren üst "
                   'düzey bir soru kalıbıdır.',
  'cues': [(22440,
            26280,
            'Did it ever occur to you that I might be the one who deserves your confidence and your trust?',
            'Güvenini ve itimadını hak eden kişinin ben olabileceğim hiç aklına geldi mi?'),
           (26280,
            28960,
            'Not your sons, not Jaime or Tyrion, but me.',
            'Oğulların değil, Jaime ya da Tyrion değil; ben.'),
           (29040,
            34680,
            'Did it ever occur to you that your daughter might be the only one listening to you, that she might have '
            'the most to contribute to your legacy?',
            'Seni dinleyen tek kişinin kızın olabileceği, mirasına en çok katkıyı onun sağlayabileceği hiç aklına '
            'geldi mi?'),
           (34680, 37400, 'All right. Contribute.', 'Pekâlâ. Katkı sağla.')],
  'correctTr': 'Cersei güveni ve mirasa katkıyı oğullardan çok kendisinin hak ettiğini savunur; Tywin de bunu '
               'kanıtlamasını ister.',
  'distractorsTr': ['Cersei babasının mirasını Jaime ve Tyrion arasında bölüştürmesi gerektiğini savunur; Tywin bunu '
                    'reddeder.',
                    "Tywin, Cersei'nin güvenini kaybettiğini söyleyip onu odadan çıkarır; Cersei artık işlere "
                    'karışmayacağını bildirir.']},
 {'challengeId': 'cmp_got_robb_edmure',
  'videoId': 'Ps0Ld0xDo6Q',
  'franchise': 'Game of Thrones',
  'sceneTitleTr': 'Emirlere Uymayan Zafer',
  'category': 'SERIES',
  'cefrLevel': 'B2',
  'accent': 'EN-GB',
  'startSeconds': 30,
  'endSeconds': 49,
  'keyExpressionEn': 'seized an opportunity',
  'keyExpressionTr': 'bir fırsatı değerlendirmek / yakalamak',
  'explanationTr': "'It's not about glory' ('mesele şan şöhret değil') ve 'seize an opportunity' ('fırsatı yakalamak') "
                   'stratejik diyaloglarda sık geçer.',
  'cues': [(30560, 32000, "It's not about glory.", 'Mesele şan şöhret değil.'),
           (34240,
            36400,
            'Your instructions were to wait for him to come to you.',
            'Aldığın talimat, onun sana gelmesini beklemekti.'),
           (37040,
            39600,
            'I seized an opportunity. — What value was the mill?',
            'Bir fırsatı değerlendirdim. — Değirmenin ne değeri vardı?'),
           (40560,
            47800,
            'The Mountain was garrisoned across the river from it. — Is he there now? — Of course not. We took the '
            'fight to him. He could not withstand us.',
            'Dağ nehrin karşısında konuşlanmıştı. — Şimdi orada mı? — Elbette hayır. Savaşı ona götürdük. Bize '
            'dayanamadı.')],
  'correctTr': "Robb bekleme emrine uyulmadığını hatırlatır; Edmure ise fırsatı değerlendirip Dağ'ı nehrin karşısından "
               'püskürttüklerini savunur.',
  'distractorsTr': ["Robb değirmeni ele geçirdiği için Edmure'u över; Edmure ise düşmanın hâlâ nehrin karşısında "
                    'beklediğini bildirir.',
                    'Edmure emirleri yanlış anladığını kabul eder ve ağır kayıplar yüzünden değirmenden çekildiklerini '
                    'itiraf eder.']},
 {'challengeId': 'cmp_office_still_have_a_job',
  'videoId': 'TOB2vzPfxNA',
  'franchise': 'The Office',
  'sceneTitleTr': 'İşim Hâlâ Duruyor mu?',
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 8,
  'endSeconds': 26,
  'keyExpressionEn': 'bringing over a ton of clients',
  'keyExpressionTr': 'bir sürü müşteri getirmek',
  'explanationTr': "'Frankly' ('açıkçası'), 'smoothly' ('sorunsuzca') ve 'a ton of' ('bir sürü') ofis ve iş "
                   'İngilizcesinde sürekli kullanılır.',
  'cues': [(8000,
            15000,
            'You have a job. Frankly, you have a job because Ryan and Pam are starting with us as salesmen.',
            'İşin var. Açıkçası işin var çünkü Ryan ve Pam bizde satış temsilcisi olarak başlıyor.'),
           (15000, 17200, 'Wait, what? How is that going to work?', 'Bir dakika, ne? Bu nasıl yürüyecek?'),
           (17200,
            25000,
            "It's going to work very smoothly because Pam and Ryan are bringing over a ton of clients from Michael "
            'Scott Paper Company. — I mean, the clients you stole from us.',
            "Çok sorunsuz yürüyecek çünkü Pam ve Ryan, Michael Scott Kâğıt Şirketi'nden bir sürü müşteri getiriyor. — "
            'Yani bizden çaldığınız müşterileri.')],
  'correctTr': "Ryan ve Pam'in müşteri getireceği için işinin sürdüğünü duyan çalışan şaşırır ve o müşterilerin "
               'kendilerinden çalındığını söyler.',
  'distractorsTr': ["Yönetici, Ryan ve Pam'in şirketten ayrıldığını ve tüm müşteri portföyünün ekipteki diğer satış "
                    'temsilcilerine eşit dağıtılacağını açıklar.',
                    "Çalışan satış bölümünde üst bir pozisyona terfi ettiğini öğrenir ve Michael Scott'ın şirketinden "
                    'gelen müşterileri sevinçle karşılar.']},
 {'challengeId': 'cmp_b99_drum_roll',
  'videoId': '0zJLltYWtNA',
  'franchise': 'Brooklyn Nine-Nine',
  'sceneTitleTr': "Yüzbaşı Holt'un Davul Rulosu",
  'category': 'SERIES',
  'cefrLevel': 'B2',
  'accent': 'EN-US',
  'startSeconds': 14,
  'endSeconds': 28,
  'keyExpressionEn': 'default to',
  'keyExpressionTr': 'varsayılan olarak ... seçmek / yönelmek',
  'explanationTr': "'Default to' ('aksine bilgi yoksa varsayılan olarak seçmek') ve 'ruin a fun thing' ('eğlenceli bir "
                   "şeyi mahvetmek') keskin bir mizah oluşturur.",
  'cues': [(14300, 15800, 'Drum roll, please.', 'Davul sesi lütfen.'),
           (20300, 21200, "That's your drum roll?", 'Senin davul rulon bu mu?'),
           (21200,
            24200,
            "When a tempo isn't specified, any reasonable person would default to lento.",
            'Tempo belirtilmediğinde, aklı başında her insan varsayılan olarak lento (yavaş tempo) seçer.'),
           (24200,
            26600,
            "Well, it's terrible, and you ruined a fun thing.",
            'Eh, berbat oldu ve eğlenceli bir şeyi mahvettin.')],
  'correctTr': 'Yüzbaşı Holt davul rulosunu aşırı yavaş yapınca eleştirilir; lento seçtiğini savunsa da eğlenceyi '
               'bozmakla suçlanır.',
  'distractorsTr': ['Yüzbaşı Holt davul rulosunu hızlı çaldığı için kimse duyuruyu duyamaz ve baştan yapmasını '
                    'isterler.',
                    'Yüzbaşı Holt davul çalmayı bilmediğini itiraf edip özür diler; ekibi ise bu performansını oldukça '
                    'komik bulur.']},
 {'challengeId': 'cmp_b99_store_robbery',
  'videoId': 'GbtF3oA7NMM',
  'franchise': 'Brooklyn Nine-Nine',
  'sceneTitleTr': 'Mağaza Soygunu Soruşturması',
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 40,
  'endSeconds': 63,
  'keyExpressionEn': 'get it together',
  'keyExpressionTr': 'kendini toparlamak',
  'explanationTr': "'Get it together' ('kendini toparla') ve 'had access to' ('erişimi olan') polisiye ve günlük iş "
                   'dilinde çok yaygındır.',
  'cues': [(40960,
            46040,
            'Get it together, man. Okay, so the store was hit about two hours ago.',
            'Kendini toparla dostum. Tamam, demek mağaza yaklaşık iki saat önce soyuldu.'),
           (46040,
            49360,
            'They took mostly tablets, laptops, and cameras.',
            'Çoğunlukla tablet, dizüstü bilgisayar ve kamera almışlar.'),
           (54160,
            57600,
            "I'd like a list of all your employees who ever had access to the store.",
            'Mağazaya erişimi olmuş tüm çalışanlarınızın bir listesini istiyorum.'),
           (57800,
            61700,
            "I'd also like to apologize for my partner. His parents didn't give him enough attention.",
            'Ayrıca ortağım adına özür dilemek isterim. Anne babası ona yeterince ilgi göstermemiş.')],
  'correctTr': 'Dedektif iki saat önce elektronik eşyaların çalındığını belirler; çalışan listesini ister ve şakayla '
               'ortağı adına özür diler.',
  'distractorsTr': ['Dedektif soygunun dün gece gerçekleştiğini ve kasadan yalnız nakit alındığını belirler; mağaza '
                    'müdürünü gözaltına alır.',
                    'Mağaza sahibi gizlilik gerekçesiyle çalışan listesini vermeyi reddeder ve iki dedektifin '
                    'çekilmesini ister.']},
 {'challengeId': 'cmp_modern_family_shopping',
  'videoId': 't1c9_dILdsI',
  'franchise': 'Modern Family',
  'sceneTitleTr': 'Noel Alışverişi Listesi',
  'category': 'SERIES',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 0,
  'endSeconds': 19,
  'keyExpressionEn': 'where do we stand',
  'keyExpressionTr': 'ne durumdayız / işler ne aşamada',
  'explanationTr': "'Thought I'd lost you' ('seni kaybettim sandım') ve 'Where do we stand?' ('ne durumdayız?') günlük "
                   'sohbetlerde çok doğal ifadelerdir.',
  'cues': [(0, 2200, "Oh, there you are. I thought I'd lost you.", 'Ah, işte buradasın. Seni kaybettim sandım.'),
           (2200,
            5000,
            "Oh, I'm sorry. I may have taken a few minutes to try out a futon.",
            'Ah, kusura bakma. Bir çekyatı denemek için birkaç dakika oyalanmış olabilirim.'),
           (7000, 9500, 'Where do we stand? — I think we have everything.', 'Ne durumdayız? — Sanırım her şeyi aldık.'),
           (11000, 12500, 'Except the ladybug nightlight for Lily.', 'Lily için uğur böcekli gece lambası hariç.'),
           (16000, 18000, "Okay, great. I'll see you in line.", 'Tamam, harika. Kasa sırasında görüşürüz.')],
  'correctTr': "Biri çekyat denerken oyalandığı için özür diler; Lily'nin lambası hariç her şeyi aldıklarını görüp "
               'kasada buluşmaya karar verirler.',
  'distractorsTr': ['İkili kalabalık mağazada birbirini tamamen kaybeder ve listedeki hiçbir hediyeyi bulamadıkları '
                    'için alışverişi ertesi güne bırakırlar.',
                    "Lily'nin uğur böcekli gece lambasını çoktan aldıklarını fark ederler ama denedikleri çekyatı "
                    'kasadan geçirmek için uzun süre beklerler.']},
 {'challengeId': 'cmp_modern_family_phil_day',
  'videoId': '-KDS_NuXYHI',
  'franchise': 'Modern Family',
  'sceneTitleTr': "Phil'in Sorun Çözme Günü",
  'category': 'SERIES',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 0,
  'endSeconds': 25,
  'keyExpressionEn': 'going around solving',
  'keyExpressionTr': 'dolaşıp (sorunları) çözmek',
  'explanationTr': "'Welcome you to the neighborhood' ('mahalleye hoş geldin demek') ve 'by the way' ('bu arada') "
                   'günlük Amerikan konuşmasının vazgeçilmezleridir.',
  'cues': [(0, 4000, 'Hey kids, how was your day?', 'Hey çocuklar, gününüz nasıl geçti?'),
           (4000,
            10000,
            "I knew the answer to that question. I'd had kind of a busy day going around solving everyone's problems.",
            'O sorunun cevabını biliyordum. Etrafı dolaşıp herkesin sorunlarını çözmekle epey yoğun bir gün '
            'geçirmiştim.'),
           (10000,
            14000,
            'I started by going to see my buddy, Stavros the florist.',
            "İşe ahbabım çiçekçi Stavros'u görmeye giderek başladım."),
           (18000,
            24000,
            'I just wanted to welcome you to the neighborhood. — Well, thank you. — Yeah, I brought you some '
            'sandwiches, by the way.',
            'Sadece mahalleye hoş geldin demek istedim. — Çok teşekkürler. — Evet, bu arada sana biraz sandviç '
            'getirdim.')],
  'correctTr': "Phil gün boyu herkesin sorunlarını çözdüğünü anlatır; işe çiçekçi Stavros'a sandviç götürerek "
               'başladığını söyler.',
  'distractorsTr': ['Phil bütün gün evde dinlendiğini, akşamüstü ise çocuklarıyla mahalledeki çiçekçiden sandviç '
                    'aldığını anlatır.',
                    "Çiçekçi Stavros, Phil'in evine uğrayıp mahalleden taşınacağını haber verir ve herkese sandviç "
                    'ikram eder.']},
 {'challengeId': 'cmp_seinfeld_puffy_shirt',
  'videoId': '3qWFSBqAxR4',
  'franchise': 'Seinfeld',
  'sceneTitleTr': 'Kabarık Korsan Gömleği',
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 24,
  'endSeconds': 40,
  'keyExpressionEn': "in two months' time",
  'keyExpressionTr': 'iki ay içinde / iki aya kalmaz',
  'explanationTr': "'Glad I ironed it' ('ütülediğime sevindim') ve 'in two months' time' ('iki ay içinde') çok doğal "
                   'zaman ve duygu kalıplarıdır.',
  'cues': [(24000,
            29000,
            "See, I'm glad I ironed it. It's perfect. Look at it, it's fantastic.",
            'Bak, ütülediğime sevindim. Mükemmel. Şuna bak, harika.'),
           (29000,
            33000,
            "Kramer, how am I going to wear this? I can't wear this.",
            'Kramer, bunu nasıl giyeceğim? Bunu giyemem.'),
           (33000,
            35000,
            'Hey, this looks better than anything you own.',
            'Hey, bu sahip olduğun her şeyden daha iyi görünüyor.'),
           (35000,
            39200,
            "You know, in two months' time, everybody's going to be wearing the pirate look.",
            'Biliyor musun, iki aya kalmaz herkes bu korsan tarzını giyecek.')],
  'correctTr': 'Kramer ütülediği gömleğin harika olduğunu ve herkesin korsan tarzı giyeceğini savunurken Jerry bunu '
               'giyemeyeceğini söyler.',
  'distractorsTr': ['Jerry kabarık gömleği çok beğenir ama Kramer gömleğin ütüsünün bozulduğunu söyleyip giymesine '
                    'engel olur.',
                    "Kramer korsan tarzının iki ay önce modasının geçtiğini belirtir ve Jerry'ye kendi dolabından "
                    'başka bir gömlek verir.']},
 {'challengeId': 'cmp_seinfeld_clicked',
  'videoId': 'JVte31KnZis',
  'franchise': 'Seinfeld',
  'sceneTitleTr': 'İlk Anda Uyum Sağlamak',
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 3,
  'endSeconds': 17,
  'keyExpressionEn': 'we just clicked',
  'keyExpressionTr': 'hemen anlaştık / elektriğimiz tuttu',
  'explanationTr': "'We just clicked' ('hemen kaynaştık, enerjimiz tuttu') ve 'consists of' ('...den oluşur') günlük "
                   'İngilizcede çok değerlidir.',
  'cues': [(3000,
            5000,
            "You've been hiding her from us. You must really like her.",
            'Onu bizden saklıyordun. Ondan gerçekten çok hoşlanıyor olmalısın.'),
           (5000,
            8000,
            'Oh, Jerry, the minute I saw this girl, we just clicked.',
            'Ah Jerry, bu kızı gördüğüm anda hemen enerjimiz tuttu.'),
           (8000,
            13000,
            "She's got such a nice face. Her eyes, her mouth, her nose.",
            'Öyle güzel bir yüzü var ki. Gözleri, ağzı, burnu.'),
           (13000, 16000, 'We know what a face consists of.', 'Bir yüzün nelerden oluştuğunu biliyoruz.')],
  'correctTr': 'Arkadaşları kızı sakladığı için çok hoşlandığını söyler; George anlaştıklarını belirtip yüzünün '
               'parçalarını sayınca alay edilir.',
  'distractorsTr': ['George yeni tanıştığı kızla ilk dakikadan hiç anlaşamadığını anlatır ve akşamki buluşmayı iptal '
                    'etmek için arkadaşlarından yardım ister.',
                    "Jerry ve Elaine, George'un yeni kız arkadaşını yıllar öncesinden tanıdıklarını söyler ve "
                    'özellikle onun gülüşünü çok beğendiklerini ekler.']},
 {'challengeId': 'cmp_himym_boy_scout',
  'videoId': 'FIbj1eDv0HQ',
  'franchise': 'How I Met Your Mother',
  'sceneTitleTr': 'İzci Her Zaman Hazırlıklıdır',
  'category': 'SERIES',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 0,
  'endSeconds': 19,
  'keyExpressionEn': 'always prepared',
  'keyExpressionTr': 'her zaman hazırlıklı',
  'explanationTr': "'Former Boy Scout' ('eski izci') ve 'prepared for emergencies' ('acil durumlara hazırlıklı') "
                   'arkadaş grubunun şakalarına zemin hazırlar.',
  'cues': [(0, 3260, 'Guys, guys, guys, this storm is serious.', 'Arkadaşlar, arkadaşlar, bu fırtına ciddi.'),
           (3260,
            7000,
            'Luckily, you are friends with a former Boy Scout, and a Boy Scout is always what?',
            'Neyse ki eski bir izciyle arkadaşsınız, peki bir izci her zaman nedir?'),
           (7000,
            9500,
            'Unpopular? Beaten up? Going to the movies with his mom?',
            'Popüler olmayan mı? Dayak yiyen mi? Annesiyle sinemaya giden mi?'),
           (9500, 11500, 'A Boy Scout is always prepared.', 'Bir izci her zaman hazırlıklıdır.'),
           (15800, 18200, 'Prepared for emergencies.', 'Acil durumlara hazırlıklı.')],
  'correctTr': 'Ted fırtınanın ciddi olduğunu söyleyip eski izci olarak daima hazırlıklı olduğunu vurgular ama '
               'arkadaşları izcilikle dalga geçer.',
  'distractorsTr': ['Ted yaklaşan fırtına için hiçbir hazırlık yapmadığını itiraf eder ve arkadaşlarından acilen '
                    'markete gidip malzeme almalarını ister.',
                    "Arkadaşları Ted'in eski izci deneyiminden oldukça etkilenir ve fırtına bitene kadar onun "
                    'belirlediği tüm kurallara uymaya söz verir.']},
 {'challengeId': 'cmp_friends_love_toast',
  'videoId': 'VwMhgN0GtUc',
  'franchise': 'Friends',
  'sceneTitleTr': "Ross'un 'L-O-V-E' Kadehi",
  'category': 'SERIES',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 58,
  'endSeconds': 76,
  'keyExpressionEn': 'surprising turn of events',
  'keyExpressionTr': 'olayların şaşırtıcı gelişimi / beklenmedik dönüş',
  'explanationTr': "'Turn of events' ('olayların gidişatı') ve 'by the way' ('bu arada') Ross'un aslında hiç rahat "
                   'olmadığı hâlde rahat görünme çabasını yansıtır.',
  'cues': [(58000,
            69000,
            'E is for how extremely normal I find it that you two are together.',
            'E harfi, ikinizin birlikte olmasını ne kadar son derece normal bulduğum için.'),
           (71000, 74500, 'And that one day you might get married.', 'Ve bir gün evlenebilecek olmanız için.')],
  'correctTr': 'Ross, E harfini kullanarak ikilinin birlikte olmasını ve bir gün evlenebilmesini son derece normal '
               'bulduğunu iddia eder.',
  'distractorsTr': ["Ross, Rachel ve Joey'nin beklenmedik ayrılığına çok üzüldüğünü söyleyip onları yeniden "
                    'barıştırmak adına kadehini havaya kaldırır.',
                    'Ross, ikilinin evlenmesine en başından beri kesinlikle karşı çıktığını açıkça ilan eder ve '
                    'sinirlenerek yemek masasını terk eder.']},
 {'challengeId': 'cmp_lion_king_kingdom',
  'videoId': 'JawCb15MWLc',
  'franchise': 'The Lion King',
  'sceneTitleTr': 'Işığın Dokunduğu Her Yer',
  'category': 'ANIMATION',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 0,
  'endSeconds': 34,
  'keyExpressionEn': 'beyond our borders',
  'keyExpressionTr': 'sınırlarımızın ötesinde',
  'explanationTr': "'Rises and falls' ('yükselir ve batar') ve 'beyond our borders' ('sınırlarımızın ötesinde') "
                   "Mufasa'nın bilge anlatımını netleştirir.",
  'cues': [(0,
            8000,
            'Look, Simba. Everything the light touches is our kingdom.',
            'Bak Simba. Işığın dokunduğu her yer bizim krallığımız.'),
           (10000,
            22000,
            "A king's time as ruler rises and falls like the sun. One day, Simba, the sun will set on my time here, "
            'and will rise with you as the new king.',
            'Bir kralın hükümdarlık zamanı güneş gibi doğar ve batar. Bir gün Simba, güneş benim zamanım için batacak '
            've yeni kral olarak seninle doğacak.'),
           (25000,
            29000,
            'Everything the light touches? What about that shadowy place?',
            'Işığın dokunduğu her yer mi? Peki ya şu gölgeli yer?'),
           (29000,
            33000,
            "That's beyond our borders. You must never go there, Simba.",
            'Orası sınırlarımızın ötesinde. Oraya asla gitmemelisin, Simba.')],
  'correctTr': "Mufasa ışığın dokunduğu her yerin krallıkları olduğunu ve Simba'nın kral olacağını anlatır; gölgeli "
               'yere gitmemesini tembihler.',
  'distractorsTr': ["Mufasa gölgeli yerin krallığın en güvenli bölgesi olduğunu söyler ve Simba'dan büyüyünce orayı "
                    'keşfetmesini ister.',
                    'Simba kral olmak istemediğini belirtir; Mufasa ise güneş batmadan yeni sınırları birlikte '
                    'çizmelerini önerir.']},
 {'challengeId': 'cmp_lion_king_circle_of_life',
  'videoId': 'JawCb15MWLc',
  'franchise': 'The Lion King',
  'sceneTitleTr': 'Yaşam Döngüsü ve Denge',
  'category': 'ANIMATION',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 44,
  'endSeconds': 72,
  'keyExpressionEn': 'a delicate balance',
  'keyExpressionTr': 'hassas bir denge',
  'explanationTr': "'Delicate balance' ('hassas denge') ve 'connected in the great circle of life' ('büyük yaşam "
                   "döngüsünde birbirine bağlı') güçlü bir bütünlük kurar.",
  'cues': [(44000,
            48000,
            'Everything you see exists together in a delicate balance.',
            'Gördüğün her şey hassas bir denge içinde bir arada var olur.'),
           (48000,
            56000,
            'As king, you need to understand that balance and respect all the creatures, from the crawling ant to the '
            'leaping antelope.',
            'Kral olarak bu dengeyi anlaman ve sürünen karıncadan sıçrayan antiloba kadar tüm canlılara saygı duyman '
            'gerekir.'),
           (56000, 58000, "Dad, don't we eat the antelope?", 'Baba, biz antilopları yemiyor muyuz?'),
           (58000,
            71000,
            'Yes, Simba, but let me explain. When we die, our bodies become the grass, and the antelope eat the grass. '
            'And so we are all connected in the great circle of life.',
            'Evet Simba, ama bırak açıklayayım. Biz öldüğümüzde bedenlerimiz ota dönüşür ve antiloplar o otları yer. '
            'Böylece hepimiz büyük yaşam döngüsünde birbirimize bağlıyız.')],
  'correctTr': 'Mufasa canlılara saygı duyulan hassas dengeyi anlatır; öldüklerinde bedenlerinin ota dönüşüp '
               'antilopları beslediğini açıklar.',
  'distractorsTr': ['Mufasa aslanların artık antilopları avlamayı bırakması gerektiğini çünkü karıncaların doğadaki '
                    'dengeyi tek başına koruduğunu söyler.',
                    'Simba büyük yaşam döngüsünü zaten ayrıntılarıyla bildiğini söyler ve babasına antilopların '
                    'yaşadığı uzak vadiyi göstermek ister.']},
 {'challengeId': 'cmp_nemo_shark_pledge',
  'videoId': 'c6mVl6fAxLw',
  'franchise': 'Finding Nemo',
  'sceneTitleTr': 'Balıklar Arkadaştır, Yemek Değil!',
  'category': 'ANIMATION',
  'cefrLevel': 'A2',
  'accent': 'EN-AU',
  'startSeconds': 0,
  'endSeconds': 22,
  'keyExpressionEn': 'change this image',
  'keyExpressionTr': 'bu imajı / algıyı değiştirmek',
  'explanationTr': "'Come to order' ('toplantı başlamak') ve 'mindless eating machine' ('düşüncesiz yeme makinesi') "
                   'köpekbalıklarının mizahi yeminini oluşturur.',
  'cues': [(0,
            9800,
            'Right then. The meeting has officially come to order. Let us all say the pledge.',
            'Pekâlâ o zaman. Toplantı resmen başlamıştır. Hep birlikte yemini okuyalım.'),
           (9800,
            17560,
            'I am a nice shark, not a mindless eating machine. If I am to change this image, I must first change '
            'myself.',
            'Ben iyi bir köpekbalığıyım, düşüncesiz bir yeme makinesi değilim. Bu algıyı değiştireceksem, önce kendimi '
            'değiştirmeliyim.'),
           (17560, 21360, 'Fish are friends, not food.', 'Balıklar arkadaştır, yemek değil.')],
  'correctTr': 'Köpekbalıkları yeme makinesi olmadıklarına, kendilerini değiştireceklerine ve balıkların yemek değil '
               'arkadaş olduğuna yemin eder.',
  'distractorsTr': ['Köpekbalıkları toplantıyı erken bitirip yalnızca küçük balıkları avlamaya, büyük balıkları ise '
                    'dost saymaya karar verir.',
                    'Köpekbalıklarının lideri imajlarını düzeltmek için balıklardan tamamen uzaklaşıp başka bir '
                    'okyanusa taşınacaklarını duyurur.']},
 {'challengeId': 'cmp_spiderverse_leap_of_faith',
  'videoId': 'yoS74R-qKIY',
  'franchise': 'Spider-Man: Into the Spider-Verse',
  'sceneTitleTr': 'İnanç Sıçrayışı',
  'category': 'ANIMATION',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 19,
  'endSeconds': 46,
  'keyExpressionEn': 'a leap of faith',
  'keyExpressionTr': 'inanç sıçrayışı / güvenip adım atmak',
  'explanationTr': "'A spark in you' ('içindeki kıvılcım') ve 'a leap of faith' ('sonucundan emin olmadan güvenle "
                   "atılan adım') İngilizcenin en güzel deyimlerindendir.",
  'cues': [(19000,
            27000,
            "I see this spark in you. It's amazing. Whatever you choose to do with it, you'll be great.",
            'Sende bu kıvılcımı görüyorum. İnanılmaz. Onunla ne yapmayı seçersen seç, harika olacaksın.'),
           (27000,
            32500,
            "Our family doesn't run from things. You're the best of all of us, Miles.",
            'Bizim ailemiz işlerden kaçmaz. Hepimizin en iyisi sensin, Miles.'),
           (33000,
            39000,
            "When do I know I'm Spider-Man? — You won't.",
            'Örümcek Adam olduğumu ne zaman anlayacağım? — Anlamayacaksın.'),
           (41000, 45000, "That's all it is, Miles. A leap of faith.", 'Bütün mesele bu, Miles. Bir inanç sıçrayışı.')],
  'correctTr': "Miles'a içindeki kıvılcımla harika olacağı ve hazır olduğunu kesin bilemeyeceği, bunun bir inanç "
               'sıçrayışı olduğu söylenir.',
  'distractorsTr': ["Miles'a Örümcek Adam olmaya henüz hiç hazır olmadığı ve ailesinin güvenliği için bir süre "
                    'şehirden uzaklaşması gerektiği anlatılır.',
                    "Peter, Miles'a zorlu eğitim testlerinin tamamını geçtiği gün Örümcek Adam olduğunu kesin olarak "
                    'anlayacağını açıkça garanti eder.']},
 {'challengeId': 'cmp_shrek_do_the_roar',
  'videoId': '6I5B0jyLBUg',
  'franchise': 'Shrek Forever After',
  'sceneTitleTr': 'Kükremeyi Yapar mısın?',
  'category': 'ANIMATION',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 14,
  'endSeconds': 32,
  'keyExpressionEn': "I'd rather not",
  'keyExpressionTr': 'yapmamayı tercih ederim / istemem',
  'explanationTr': "'I'd rather not' ('yapmamayı tercih ederim') bir ricayı kibar ama net biçimde geri çevirmenin en "
                   'doğal yoludur.',
  'cues': [(14000,
            20000,
            "Excuse me, Mr. Shrek, could you do that ogre roar of yours for my son? He's a big, big fan.",
            'Afedersiniz Bay Shrek, oğlum için şu dev kükremenizi yapabilir misiniz? Sizin çok büyük bir hayranınız.'),
           (20000, 21200, 'Do the roar.', 'Kükremeyi yap.'),
           (21200,
            24200,
            "You know, I'd rather not. It's my kids' birthday party.",
            'Biliyor musunuz, yapmasam daha iyi. Çocuklarımın doğum günü partisi.'),
           (25000,
            31000,
            "Uh, honey, why don't you go check on the cake? — Sure. — And don't forget the candles.",
            'Şey, hayatım, gidip pastaya bir baksana? — Tabii. — Mumları da unutma.')],
  'correctTr': "Bir baba oğlu için Shrek'ten kükremesini ister; Shrek çocuklarının doğum günü olduğu için reddedip "
               'eşine pastaya bakmasını önerir.',
  'distractorsTr': ['Shrek küçük hayranını kırmamak için yüksek sesle kükrer ve pastadaki tüm mumları tek seferde '
                    'söndürür.',
                    "Baba, Shrek'in kükremesinin oğlunu korkuttuğunu söyleyip doğum günü partisi bitmeden hemen "
                    'ayrılmak ister.']},
 {'challengeId': 'cmp_frozen_sky_is_awake',
  'videoId': 'WKaIjiGrpfY',
  'franchise': 'Frozen',
  'sceneTitleTr': 'Gökyüzü Uyandı, Oyun Zamanı!',
  'category': 'ANIMATION',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 3,
  'endSeconds': 21,
  'keyExpressionEn': 'go back to sleep',
  'keyExpressionTr': 'geri uyu / uykuna dön',
  'explanationTr': "'Go back to sleep' ('geri uyu') ve 'play by yourself' ('kendi başına oyna') günlük aile içi "
                   'konuşmaların en net ifadelerindendir.',
  'cues': [(3000, 7000, 'Elsa! Wake up! Wake up! Wake up!', 'Elsa! Uyan! Uyan! Uyan!'),
           (8000, 10000, 'Anna, go back to sleep.', 'Anna, geri uyu.'),
           (11000,
            18000,
            "I just can't. The sky's awake, so I'm awake, so we have to play.",
            'Yapamıyorum. Gökyüzü uyandı, o yüzden ben de uyandım, demek ki oynamalıyız.'),
           (18000, 20000, 'Go play by yourself.', 'Git kendi başına oyna.')],
  'correctTr': "Anna ablası Elsa'yı uyandırıp gökyüzü uyandığı için oynamaları gerektiğini söyler; uyumak isteyen Elsa "
               'da tek oynamasını ister.',
  'distractorsTr': ["Elsa kardeşi Anna'yı sabah erkenden uyandırıp dışarıda kar yağdığını haber verir ama uykusunu "
                    'alamayan Anna yataktan çıkmak istemez.',
                    'Anna geceleri gökyüzünün fazla karanlık olduğunu söyleyip korktuğu için sabaha kadar ablası '
                    "Elsa'nın odasında kalmak istediğini belirtir."]},
 {'challengeId': 'cmp_spongebob_krabby_patty',
  'videoId': 'HOBDzc1ME5M',
  'franchise': 'SpongeBob SquarePants',
  'sceneTitleTr': "Squidward'ın Yengeç Burger İnadı",
  'category': 'ANIMATION',
  'cefrLevel': 'A2',
  'accent': 'EN-US',
  'startSeconds': 4,
  'endSeconds': 27,
  'keyExpressionEn': 'no wonder',
  'keyExpressionTr': 'şaşmamalı / belli ki ondan',
  'explanationTr': "'Good one' ('iyi şakaydı') ve 'No wonder...' ('şaşmamalı, demek o yüzden...') günlük İngilizcede "
                   'çok sık duyulur.',
  'cues': [(4000,
            8000,
            'Good one, Squidward. Everyone loves Krabby Patties.',
            "İyi şakaydı Squidward. Herkes Yengeç Burger'i sever."),
           (8000,
            16000,
            "Yeah, well, not me. — You know what we say: the only people who don't like a Krabby Patty have never "
            'tasted one.',
            "Evet ama ben sevmiyorum. — Ne derler bilirsin: Yengeç Burger'i sevmeyen tek insanlar onu hiç tatmamış "
            'olanlardır.'),
           (16000, 20000, "That's me. Never had one. Never will.", 'İşte o benim. Hiç yemedim. Asla da yemeyeceğim.'),
           (22000,
            26000,
            "Well, you've got to have one right now. No wonder you're always so miserable.",
            'Öyleyse hemen şimdi bir tane yemelisin. Hep bu kadar mutsuz olmana şaşmamalı.')],
  'correctTr': 'SüngerBob burgeri sevmeyenlerin hiç tatmadığını söyler; Squidward hiç yemediğini deyince mutsuzluğunu '
               'buna bağlayıp tatmasını ister.',
  'distractorsTr': ["Squidward, Yengeç Burger'i daha önce bir kez denediğini ve tadını hiç beğenmediği için bir daha "
                    'asla yemeyeceğini kesin dille söyler.',
                    "SüngerBob, Squidward'ın Yengeç Burger sevmemesini saygıyla karşılar ve ona mutfakta tamamen "
                    'farklı bir akşam yemeği yapmayı teklif eder.']},
 {'challengeId': 'cmp_spongebob_shell_city',
  'videoId': '7nUDA-4vD9g',
  'franchise': 'SpongeBob SquarePants',
  'sceneTitleTr': 'Kabuk Şehri Uyarısı',
  'category': 'ANIMATION',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 0,
  'endSeconds': 19,
  'keyExpressionEn': "what's worse",
  'keyExpressionTr': 'daha da kötüsü',
  'explanationTr': "'What's worse' ('daha da kötüsü') ve 'outskirts of the city' ('şehrin dış kesimleri') macera "
                   'anlatımında net yapı kurar.',
  'cues': [(0,
            4000,
            'Listen, you guys, the road to Shell City is really dangerous.',
            "Dinleyin çocuklar, Kabuk Şehri'ne giden yol gerçekten tehlikeli."),
           (4000,
            7000,
            "There's crooks, killers, and monsters everywhere.",
            'Her yerde dolandırıcılar, katiller ve canavarlar var.'),
           (7000,
            12000,
            "And what's worse, there's a giant cyclops who guards the outskirts of the city and preys on innocent sea "
            'creatures.',
            'Daha da kötüsü, şehrin dışını koruyan ve masum deniz canlılarını avlayan dev bir tepegöz var.'),
           (12000,
            18000,
            "Don't let him catch you, because if he does, he'll take you back to his lair and you'll never be seen "
            'again.',
            'Sizi yakalamasına izin vermeyin, çünkü yakalarsa sizi inine götürür ve bir daha asla görülmezsiniz.')],
  'correctTr': 'Mindy yolun canavarlarla dolu olduğunu ve şehrin dışındaki dev tepegözün deniz canlılarını avladığını '
               'söyleyip uyarır.',
  'distractorsTr': ['Mindy, Kabuk Şehri yolunun tamamen güvenli olduğunu ve dev tepegözün deniz canlılarına yolu '
                    'gösterdiğini anlatır.',
                    'Mindy, tepegözle anlaşma yaparlarsa onları inine götürmek yerine doğrudan şehrin merkezine '
                    'bırakacağını söyler.']},
 {'challengeId': 'cmp_avatar_sozin_comet',
  'videoId': 'yRfG-l_HRoE',
  'franchise': 'Avatar: The Last Airbender',
  'sceneTitleTr': "Sozin'in Kuyrukluyıldızı Dönüyor",
  'category': 'ANIMATION',
  'cefrLevel': 'B2',
  'accent': 'EN-US',
  'startSeconds': 196,
  'endSeconds': 226,
  'keyExpressionEn': 'once and for all',
  'keyExpressionTr': 'temelli olarak / bir kerede kesin olarak',
  'explanationTr': "'Once and for all' ('kesin olarak, sonsuza dek') ve 'restore balance' ('dengeyi yeniden kurmak') "
                   'güçlü B2 ifadeleridir.',
  'cues': [(196440,
            200920,
            'But that happened a hundred years ago. What does the comet have to do with the war now?',
            'Ama o yüz yıl önce oldu. Kuyrukluyıldızın şimdiki savaşla ne ilgisi var?'),
           (200920,
            211000,
            "Listen carefully. Sozin's Comet will return by the end of this summer, and Fire Lord Ozai will use its "
            'power to finish the war once and for all.',
            "Dikkatle dinle. Sozin'in Kuyrukluyıldızı bu yazın sonunda geri dönecek ve Ateş Lordu Ozai onun gücünü "
            'savaşı temelli bitirmek için kullanacak.'),
           (211000,
            218040,
            "If he succeeds, even the Avatar won't be able to restore balance to the world.",
            'Eğer başarırsa, Avatar bile dünyadaki dengeyi yeniden kuramayacak.'),
           (218040,
            224800,
            'Aang, you must defeat the Fire Lord before the comet arrives.',
            "Aang, kuyrukluyıldız gelmeden önce Ateş Lordu'nu yenmelisin.")],
  'correctTr': "Aang kuyrukluyıldızın ilgisini sorar; Roku yaz sonunda dönecek yıldızla Ozai'nin savaşı bitireceğini, "
               'gelmeden yenmesi gerektiğini söyler.',
  'distractorsTr': ["Roku, kuyrukluyıldızın yüz yıl boyunca dönmeyeceğini ve Aang'in yazı bekleyip kışın saldırması "
                    'gerektiğini anlatır.',
                    "Aang, yaklaşan kuyrukluyıldızın gücünü kullanarak Ateş Lordu'yla kalıcı bir barış anlaşması "
                    'yapmayı teklif eder.']},
 {'challengeId': 'cmp_avatar_enemy_birds',
  'videoId': '9EXdomrJLcE',
  'franchise': 'Avatar: The Last Airbender',
  'sceneTitleTr': 'Düşman Toprağında Bulut Kamuflajı',
  'category': 'ANIMATION',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 41,
  'endSeconds': 56,
  'keyExpressionEn': 'keep its mouth shut / turn us in',
  'keyExpressionTr': 'çenesini kapalı tutmak / bizi ihbar etmek',
  'explanationTr': "'Disguise ourselves as' ('kılığına girmek') ve 'turn someone in' ('birini yetkililere ihbar "
                   "etmek') çok kullanışlı günlük deyimlerdir.",
  'cues': [(41000,
            47000,
            "Great job with the cloud camo, but next time let's disguise ourselves as the kind of cloud who knows how "
            'to keep its mouth shut.',
            'Bulut kamuflajında harika iş çıkardın, ama bir dahaki sefere çenesini kapalı tutmayı bilen bir bulut '
            'kılığına girelim.'),
           (47000,
            51000,
            "Yeah, we wouldn't want a bird to hear us chatting up there and turn us in.",
            'Evet, yukarıda sohbet ettiğimizi bir kuşun duyup bizi ihbar etmesini istemeyiz.'),
           (51000,
            55000,
            "Hey, we're in enemy territory. Those are enemy birds.",
            'Hey, düşman topraklarındayız. Onlar düşman kuşları.')],
  'correctTr': 'Sokka bulutta sessiz kalmalarını ister; arkadaşı kuşlar ihbar etmez deyince düşman toprağındaki '
               'kuşların da düşman olduğunu savunur.',
  'distractorsTr': ['Sokka bulut kamuflajının hiç işe yaramadığını fark eder ve gökyüzünde yakalanmadan hemen yere '
                    'inip ormana saklanmaları gerektiğini söyler.',
                    'Ekip, gökyüzündeki dost kuşların kendilerine düşman toprakları boyunca gizlice yol göstereceğine '
                    'güvenir ve yüksek sesle sohbete devam eder.']},
 {'challengeId': 'cmp_tangled_satchel',
  'videoId': 'DNx2PHGpPwQ',
  'franchise': 'Tangled',
  'sceneTitleTr': 'Kuledeki Çanta ve Saç Pazarlığı',
  'category': 'ANIMATION',
  'cefrLevel': 'B1',
  'accent': 'EN-US',
  'startSeconds': 115,
  'endSeconds': 129,
  'keyExpressionEn': 'get out of it',
  'keyExpressionTr': 'ondan kurtulmak / işin içinden sıyrılmak',
  'explanationTr': "'Get out of it literally' ifadesindeki 'literally' ('gerçekten, kelimenin tam anlamıyla') Flynn'in "
                   'saçlara dolanmış hâline esprili bir gönderme yapar.',
  'cues': [(115040,
            120760,
            'So what do you want with my hair? To cut it? Sell it? — No!',
            'Peki saçımla ne yapmak istiyorsun? Kesmek mi? Satmak mı? — Hayır!'),
           (121600,
            127640,
            'Listen, the only thing I want to do with your hair is to get out of it. Literally.',
            'Dinle, saçınla yapmak istediğim tek şey ondan kurtulmak. Kelimenin tam anlamıyla.')],
  'correctTr': 'Rapunzel saçını kesmek ya da satmak mı istediğini sorar; Flynn tek isteğinin kelimenin tam anlamıyla '
               'ondan kurtulmak olduğunu söyler.',
  'distractorsTr': ["Flynn kuleye girerken çantasını kaybettiğini itiraf eder ve Rapunzel'in saçlarını satıp yeni bir "
                    'çanta almak istediğini söyler.',
                    "Rapunzel çantayı Flynn'e hemen geri vermeyi teklif eder ve bunun karşılığında uzun saçlarını "
                    'kesmesine yardım etmesini ister.']},
 {'challengeId': 'cmp_kung_fu_panda_destiny',
  'videoId': 'b8e5dT7-q-Q',
  'franchise': 'Kung Fu Panda',
  'sceneTitleTr': 'Ejderha Savaşçısı Kim Olmalıydı?',
  'category': 'ANIMATION',
  'cefrLevel': 'B2',
  'accent': 'EN-US',
  'startSeconds': 37,
  'endSeconds': 51,
  'keyExpressionEn': 'not meant to be',
  'keyExpressionTr': 'kaderinde olmamak / nasip olmamak',
  'explanationTr': "'Said otherwise' ('aksini söylediğinde') ve 'not meant to be' ('olması mukadder değildi') dramatik "
                   'konuşmalarda sıkça kullanılır.',
  'cues': [(37440,
            42360,
            'You were not meant to be the Dragon Warrior. That was not my fault!',
            'Ejderha Savaşçısı olman kaderinde yoktu. Bu benim hatam değildi!'),
           (42480,
            49640,
            'Not your fault? Who filled my head with dreams? Who drove me to train until my bones cracked? Who denied '
            'me my destiny?',
            'Senin hatan değil mi? Kafamı hayallerle kim doldurdu? Kemiklerim çatlayana kadar beni kim çalıştırdı? '
            'Kaderimi benden kim esirgedi?')],
  'correctTr': 'Shifu bunun kendi hatası olmadığını söyler; Tai Lung ise hayallerini kuran ve kemikleri çatlayana dek '
               'onu çalıştıranın Shifu olduğunu haykırır.',
  'distractorsTr': ["Usta Shifu, Oogway'in kararını kolayca değiştirebileceğini ama geçmişteki öfkesi yüzünden Tai "
                    "Lung'u bilerek seçmediğini açıkça itiraf eder.",
                    "Tai Lung aslında hiçbir zaman Ejderha Savaşçısı olmak istemediğini söyler ve Shifu'nun kendisini "
                    'zorla eğittiği için özür dilemesini bekler.']},
 {'challengeId': 'cmp_lego_batman_gotham',
  'videoId': 'UaS4i1mP-fs',
  'franchise': 'The LEGO Batman Movie',
  'sceneTitleTr': "Gotham'daki Suç Raporu",
  'category': 'ANIMATION',
  'cefrLevel': 'B2',
  'accent': 'EN-US',
  'startSeconds': 9,
  'endSeconds': 37,
  'keyExpressionEn': 'despite all the great work',
  'keyExpressionTr': 'tüm harika çalışmalara rağmen',
  'explanationTr': "'Despite' ('...e rağmen'), 'crime-ridden' ('suçla dolu') ve 'make a lot of sense' ('çok mantıklı "
                   "konuşmak') B2 haber/sunum dilini öğretir.",
  'cues': [(9700,
            18600,
            'However, despite all the great work Batman has done for us, Gotham City is still the most crime-ridden '
            'city in the world.',
            "Ancak, Batman'in bizim için yaptığı tüm harika çalışmalara rağmen Gotham hâlâ dünyanın en çok suç işlenen "
            'şehri.'),
           (21900,
            31100,
            "He hasn't captured Riddler. He hasn't captured Bane, or Catwoman, or Two-Face, or any of Gotham's other "
            'villains.',
            "Riddler'ı yakalamadı. Bane'i, Kedi Kadın'ı, İki Yüz'ü ya da Gotham'ın diğer kötülerinden hiçbirini "
            'yakalamadı.'),
           (31100,
            35700,
            "He's not good at his job. — Including the Joker. — She's making a lot of sense.",
            'İşinde iyi değil. — Joker de dâhil. — Çok mantıklı konuşuyor.')],
  'correctTr': "Konuşmacı Batman'e rağmen Gotham'ın hâlâ en suçlu şehir olduğunu ve kötüleri yakalayamadığını söyler; "
               'dinleyiciler hak verir.',
  'distractorsTr': ["Konuşmacı Batman sayesinde Gotham'ın en güvenli şehir olduğunu ve Joker dışındaki kötülerin "
                    'yakalandığını duyurur.',
                    "Dinleyiciler konuşmacının haksızlık yaptığını söyleyerek Batman'i alkışlar ve şehrin kahramanını "
                    'hararetle savunurlar.']},
 {'challengeId': 'cmp_rick_morty_science',
  'videoId': 'hQdp7rN6vUs',
  'franchise': 'Rick and Morty',
  'sceneTitleTr': 'Döngüyü Kır, Bilime Odaklan',
  'category': 'ANIMATION',
  'cefrLevel': 'C1',
  'accent': 'EN-US',
  'startSeconds': 10,
  'endSeconds': 27,
  'keyExpressionEn': 'hate to break it to you',
  'keyExpressionTr': 'bunu sana söylemekten nefret ediyorum ama',
  'explanationTr': "'Hate to break it to you' ('bunu sana söylemek istemezdim ama'), 'slowly fades' ('yavaşça solar') "
                   "ve 'rise above' ('üstüne çık') C1 konuşma gücü kazandırır.",
  'cues': [(10040,
            15800,
            'Listen, Morty, I hate to break it to you, but what people call love is just a chemical reaction that '
            'compels animals to breed.',
            'Dinle Morty, bunu sana söylemek istemezdim ama insanların aşk dediği şey, canlıları üremeye iten kimyasal '
            'bir tepkimeden ibaret.'),
           (15800,
            20560,
            'It hits hard, Morty, then it slowly fades, leaving you stranded in a failing marriage.',
            'Sert vurur Morty, sonra yavaşça solar ve seni çöken bir evlilikte mahsur bırakır.'),
           (20560,
            25700,
            'I did it. Your parents are going to do it. Break the cycle, Morty. Rise above. Focus on science.',
            'Ben yaptım. Anne baban da yapacak. Döngüyü kır Morty. Bunun üstüne çık. Bilime odaklan.')],
  'correctTr': 'Rick aşkın zamanla solup insanı kötü bir evlilikte bırakan kimyasal tepkime olduğunu söyler ve '
               "Morty'ye bilime odaklanmasını öğütler.",
  'distractorsTr': ["Rick aşkın insanları bir arada tutan en güçlü bağ olduğunu anlatır ve Morty'den anne babasının "
                    'sallanan evliliğini kurtarmasını ister.',
                    "Rick bilimin insan ilişkilerini çözmekte yetersiz kaldığını itiraf eder ve Morty'ye akşamki okul "
                    'dansına mutlaka katılmasını tavsiye eder.']}]

def verify_live_embed(vid: str) -> tuple[str, bool, str]:
    try:
        o_url = f"https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v={vid}&format=json"
        urllib.request.urlopen(urllib.request.Request(o_url, headers={"User-Agent": "Mozilla/5.0"}), timeout=8).read()
        e_url = f"https://www.youtube.com/embed/{vid}?enablejsapi=1&origin=https://com.aistudio.sceneline.kxmrqv"
        html = urllib.request.urlopen(
            urllib.request.Request(
                e_url,
                headers={
                    "User-Agent": "Mozilla/5.0 (Linux; Android 14)",
                    "Referer": "https://com.aistudio.sceneline.kxmrqv/player.html",
                },
            ),
            timeout=8,
        ).read().decode("utf-8", "ignore")
        m = re.search(r'previewPlayabilityStatus\\?":\{\\?"status\\?":\\?"([A-Z_]+)\\?"', html)
        status = m.group(1) if m else "UNKNOWN"
        return (vid, status == "OK", status)
    except Exception as ex:
        return (vid, False, str(ex)[:50])


def main() -> int:
    # 1. Structural & quality assertions
    seen_ids: set[str] = set()
    unique_vids: set[str] = set()
    by_cat = {"MOVIE": 0, "SERIES": 0, "ANIMATION": 0}
    by_cefr: dict[str, int] = {}

    serialized_items: list[dict] = []

    for idx, ch in enumerate(CHALLENGES):
        cid = ch["challengeId"]
        vid = ch["videoId"]
        assert cid not in seen_ids, f"Duplicate challengeId: {cid}"
        seen_ids.add(cid)
        assert VIDEO_ID_RE.match(vid), f"Invalid videoId: {vid}"
        unique_vids.add(vid)
        assert ch["category"] in by_cat, f"Invalid category: {ch['category']}"
        by_cat[ch["category"]] += 1
        by_cefr[ch["cefrLevel"]] = by_cefr.get(ch["cefrLevel"], 0) + 1

        start_s = int(ch["startSeconds"])
        end_s = int(ch["endSeconds"])
        assert 5 <= (end_s - start_s) <= 45, f"Clip bounds out of range for {cid}: {start_s}-{end_s}"

        cues_out = []
        for cue_idx, (st_ms, en_ms, en_txt, tr_txt) in enumerate(ch["cues"]):
            assert en_ms > st_ms, f"Invalid cue timing in {cid}: {st_ms}..{en_ms}"
            assert en_txt.strip() and tr_txt.strip(), f"Blank cue text in {cid}"
            cues_out.append({
                "index": cue_idx,
                "startMs": int(st_ms),
                "endMs": int(en_ms),
                "textEn": en_txt.strip(),
                "textTr": tr_txt.strip(),
            })
        assert 2 <= len(cues_out) <= 5, f"Expected 2..5 cues in {cid}, got {len(cues_out)}"

        correct_en = " ".join(c["textEn"] for c in cues_out).strip()
        assert cid in ENGLISH_DISTRACTORS, f"Missing English distractors for {cid}"
        distractors_en = ENGLISH_DISTRACTORS[cid]
        assert len(distractors_en) == 2, f"Expected 2 English distractors in {cid}"
        all_opts_text = [correct_en, distractors_en[0].strip(), distractors_en[1].strip()]
        assert len(set(all_opts_text)) == 3, f"Duplicate English options in {cid}"
        assert all(len(t) >= 24 for t in all_opts_text), f"Option too short in {cid}"
        for opt_txt in all_opts_text:
            assert not TURKISH_CHAR_RE.search(opt_txt), f"Turkish character found in English option for {cid}: {opt_txt}"
        opt_lens = [len(t) for t in all_opts_text]
        assert max(opt_lens) - min(opt_lens) <= 32, f"Option length spread too wide in {cid}: {opt_lens}"
        last_cue_end = max(c["endMs"] for c in cues_out)
        assert end_s * 1000 >= last_cue_end + 300, f"Clip cuts off final cue in {cid}: end={end_s*1000} vs cue={last_cue_end}"
        for g_idx in range(len(cues_out) - 1):
            gap_ms = cues_out[g_idx + 1]["startMs"] - cues_out[g_idx]["endMs"]
            assert gap_ms <= 5000, f"Dead silence gap {gap_ms}ms in {cid}"

        # Deterministic varied correct position (0, 1, 2) in JSON + ViewModel shuffles deterministically
        correct_slot = idx % 3
        option_texts: list[str] = ["", "", ""]
        option_texts[correct_slot] = correct_en
        d_iter = iter([distractors_en[0].strip(), distractors_en[1].strip()])
        for slot in range(3):
            if slot != correct_slot:
                option_texts[slot] = next(d_iter)

        option_ids = ["A", "B", "C"]
        options_out = [
            {"optionId": option_ids[slot], "textEn": option_texts[slot]}
            for slot in range(3)
        ]

        serialized_items.append({
            "challengeId": cid,
            "videoId": vid,
            "franchise": ch["franchise"].strip(),
            "category": ch["category"],
            "cefrLevel": ch["cefrLevel"],
            "accent": ch["accent"],
            "startSeconds": start_s,
            "endSeconds": end_s,
            "sentenceCount": len(cues_out),
            "correctOptionId": option_ids[correct_slot],
            "options": options_out,
            "cues": cues_out,
        })

    longest_correct_count = sum(
        1
        for item in serialized_items
        if len(next(o["textEn"] for o in item["options"] if o["optionId"] == item["correctOptionId"]))
        > max(len(o["textEn"]) for o in item["options"] if o["optionId"] != item["correctOptionId"])
    )
    shortest_correct_count = sum(
        1
        for item in serialized_items
        if len(next(o["textEn"] for o in item["options"] if o["optionId"] == item["correctOptionId"]))
        < min(len(o["textEn"]) for o in item["options"] if o["optionId"] != item["correctOptionId"])
    )
    assert longest_correct_count <= len(serialized_items) * 0.45, (
        f"Length bias (longest) detected: {longest_correct_count}/{len(serialized_items)}"
    )
    assert shortest_correct_count <= len(serialized_items) * 0.45, (
        f"Length bias (shortest) detected: {shortest_correct_count}/{len(serialized_items)}"
    )

    # 2. Live YouTube embed verification for EVERY unique videoId
    print(f"Live-verifying {len(unique_vids)} unique YouTube videos against embed origin...")
    failures = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
        futs = [ex.submit(verify_live_embed, vid) for vid in sorted(unique_vids)]
        for f in concurrent.futures.as_completed(futs):
            vid, ok, status = f.result()
            if not ok:
                failures.append((vid, status))

    if failures:
        print("LIVE VERIFICATION FAILURES:", failures)
        return 1

    payload = {
        "catalogVersion": "2.0.0",
        "verifiedAt": VERIFIED_DATE,
        "challengeCount": len(serialized_items),
        "challenges": serialized_items,
    }
    OUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUT_JSON.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(f"SUCCESS: Wrote {len(serialized_items)} live-verified challenges to {OUT_JSON}")
    print(f"Categories: {by_cat}")
    print(f"CEFR distribution: {by_cefr}")
    print(f"Unique videos verified OK: {len(unique_vids)}/{len(unique_vids)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
