"""
Hand-crafted, surgical English listening-comprehension distractors for all 42 `Sahne Testi` scenes.

Each entry maps `challengeId` -> `(distractor_1_en, distractor_2_en)`.
The correct English option is always the exact spoken English passage from the scene's verified
cues (`" ".join(cue_en for cue in cues)`). Every distractor preserves natural spoken English,
matching sentence count and character length while subtly changing key verbs, nouns, negations,
or punchlines across the passage so learners must genuinely understand what they hear.
"""

from __future__ import annotations

ENGLISH_DISTRACTORS: dict[str, tuple[str, str]] = {
    "cmp_hp_leviosa": (
        "Stop, stop, stop. You're going to break someone's wand off. Besides, you're holding it wrong. It's Levi-o-sa, not Levio-saa. You show me then, if you're so sure. Go on, go on!",
        "Wait, wait, wait. You're going to knock someone's hat off. Besides, you're rushing it now. It's Levio-saa, not Levi-o-sa. You try it then, if you're so smart. Come on, come on!",
    ),
    "cmp_bttf2_roads": (
        "Oh, no, no, no. You and Jennifer both move out west. It's your house, Marty. Something's got to be done about your house. Hey, Doc, you better slow down. We don't have enough fuel to get up to 88. Fuel? Where we're going, we don't need fuel.",
        "Oh, no, no, no. You and Jennifer both split up soon. It's your job, Marty. Something's got to be done about your job. Hey, Doc, you better turn around. We don't have enough street to get up to 88. Streets? Where we're going, we don't need streets.",
    ),
    "cmp_bttf_gigawatts": (
        "Thank God I've still got my watch! What on earth is this suit I'm wearing? Well, this is an astronaut suit. Astronaut suit? Of course. Because of all the rockets from the space wars.",
        "Thank God I've still got my keys! What on earth is this coat I'm wearing? Well, this is a diving suit. Diving suit? Of course. Because of all the flooding from the ocean storms.",
    ),
    "cmp_lotr_balrog": (
        "You shall not stay! I am a guardian of the Ancient Fire, keeper of the blade of Anor. The dark blade will not protect you, shadow of Udûn!",
        "You may not climb! I am a herald of the Hidden Fire, bearer of the shield of Anor. The pale fire will not defeat you, master of Udûn!",
    ),
    "cmp_matrix_red_dress": (
        "You have to understand, most of these people are now waiting to be unplugged. And many of them are so tired, so completely broken by the system, that they will fight to destroy it. Are you listening to me, Neo? Or were you watching the woman in the dark coat? I was. — Look again.",
        "You have to understand, most of these people are still trying to stay unplugged. And many of them are so afraid, so quietly trapped inside the system, that they will run to escape it. Are you following me, Neo? Or were you staring at the man in the gray suit? I was. — Look away.",
    ),
    "cmp_zorro_circle": (
        "This is called a dueling circle, the captain's ring. This circle will be your prison, your whole test. Until I let you leave, there is nothing worthy outside of it. Captain Love does not matter until I say he matters.",
        "This is called a fighting circle, the soldier's path. This circle will be your shelter, your whole home. Until I call you back, there is nothing waiting outside of it. Captain Love does not attack until I say he attacks.",
    ),
    "cmp_princess_bride_colossus": (
        "Faster! — I thought I was climbing faster. You were supposed to be this champion, this great fearless fighter, and yet he waits. Well, I'm pulling three people, and he's got only a rope. I do not accept delays. I'm just going to have to hire myself a new climber, that's all. Don't say that, Vizzini, please. — Did I make it clear that your pay is at stake?",
        "Slower! — I thought I was moving slower. You were supposed to be this monster, this great unstoppable force, and yet he slips. Well, I'm lifting four people, and he's got only a sword. I do not accept mistakes. I'm just going to have to bring myself a new guard, that's all. Don't say that, Vizzini, please. — Did I make it clear that your life is at stake?",
    ),
    "cmp_spiderman_drivers_test": (
        "Nice car for a sixteen-year-old kid. It's actually my uncle Tony's. It's a rental. — We should all have an uncle named Tony. Put your hands at eight and four. I thought it was ten and two. — It was ten and two, but now it's eight and four. You're going to lose ten points for that.",
        "Cool ride for a seventeen-year-old kid. It's actually my cousin Tony's. It's a classic. — We should all have a cousin named Tony. Keep your hands at ten and two. I thought it was nine and three. — It was nine and three, but now it's ten and two. You're going to fail the test for that.",
    ),
    "cmp_pirates_black_pearl": (
        "The Black Pearl? — It's the Pearl. I've read letters. She's been chasing down ships and harbors for near five years. Always takes new prisoners. New prisoners? Then why do the rumors stop there, I wonder?",
        "The Black Pearl? — It's the Pearl. I've heard rumors. She's been guarding the ports and islands for near twenty years. Never sinks any vessels. No vessels? Then where did the wreckage come from, I wonder?",
    ),
    "cmp_spiderman3_specimen": (
        "It weakens the reflexes of its host. Hey, pass me another sandwich. Especially memory. This could be priceless. Peter, you didn't lose any, did you?",
        "It mirrors the emotions of its host. Hey, hand me another coffee. Especially patience. This could be harmless. Peter, you didn't touch any, did you?",
    ),
    "cmp_moneyball_billy_beane": (
        "Scott? — Yes? — It's Billy Beane of the Boston Red Sox. Can we meet? — Uh, sure. You want to call us back? — Pardon me? We're at work. — What?",
        "Scott? — Yeah? — It's Billy Beane from the Oakland office. Can we chat? — Uh, fine. You want to head inside? — Excuse me? We're upstairs. — What?",
    ),
    "cmp_lotr_theoden": (
        "The honor of your throne is somewhat shaken of late, Théoden King. He's not trusted. Why should I pardon you, Gandalf Stormcrow? Dark is the day in which this traveler chooses to return.",
        "The strength of your guard is somewhat weakened of late, Théoden King. He's not invited. Why should I listen to you, Gandalf Stormcrow? Cold is the night in which this messenger chooses to speak.",
    ),
    "cmp_bttf2_take_for_a_spin": (
        "Get in the van. — No, no, no, Doc, I just woke up. Okay, Jennifer's inside. We're going to drive the new car to the lake. Well, leave her here. This doesn't involve her. Wait a minute, Doc. What are you hiding now? What happened to us last summer?",
        "Step in the car. — No, no, no, Doc, I just got home. Okay, Jennifer's waiting. We're going to test the old truck on the hill. Well, tell her to wait. This can wait till later. Hold on a second, Doc. What are you planning? What happens to us next Friday?",
    ),
    "cmp_matrix_sentient_programs": (
        "It's another rescue mission designed to show you one thing: if you are not ahead of us, you are behind them. Hidden programs. They can slip in and out of any network still linked to their towers. That means that anyone we haven't trained is potentially an ally. Inside the Matrix, they are everywhere, and they are nowhere.",
        "It's another combat exercise designed to prove one thing: if you are not fighting with us, you are hiding with them. Rogue programs. They can jump in and out of any machine still plugged into the city. That means that anyone we haven't rescued is permanently an agent. Outside the Matrix, they are everyone, and they are no one.",
    ),
    "cmp_office_bears_beets": (
        "Question. What kind of bear is fastest? That's a pointless question. False. Brown bear. Well, that's arguable. There are basically three schools of thought. Fact. Bears hate beets. Bears. Beets. Star Wars Galactica.",
        "Question. What kind of bear is biggest? That's an obvious question. Wrong. Polar bear. Well, that's uncertain. There are basically four schools of thought. Fact. Bears love beans. Bears. Beans. Battlestar Galactica.",
    ),
    "cmp_friends_high_school_crush": (
        "You know, you probably didn't notice this, but back in college, I had a secret crush on you. I guessed. — You did? Oh. I always assumed you just saw me as Monica's quiet younger brother. I did. — Oh.",
        "You know, you probably forgot about this, but back in high school, I had a tiny crush on you. I didn't. — Really? Oh. I always figured you just thought I was Monica's boring older cousin. I didn't. — Oh.",
    ),
    "cmp_friends_rachel_dad": (
        "What are you doing here? — What, a father can't stop by to take his daughter out for dinner? Oh, no, no, the father can. But since I am the neighbor, I can tell you that she's asleep, and I'll leave her a note, okay? So, goodnight. You're hiding a guest! — No, no, not a guest. Just a quiet dinner with a few friends from work.",
        "Why did you come here? — What, a father can't show up to surprise his daughter on Sunday? Oh, no, no, the father can. But since I am the landlord, I can tell you that she stepped out, and I'll give her your card, okay? So, goodbye. You're throwing a concert! — No, no, not a concert. Just a small rehearsal with some neighbors upstairs.",
    ),
    "cmp_got_cersei_tywin": (
        "Did it ever occur to you that I might be the one who deserves your kingdom and your crown? Not your brothers, not Jaime or Tyrion, but me. Did it ever occur to you that your daughter might be the only one fighting for you, that she might have the most to protect in your castle? All right. Protect it.",
        "Did it ever occur to you that I might be the one who earned your respect and your patience? Not your generals, not Jaime or Tyrion, but me. Did it ever occur to you that your daughter might be the only one standing beside you, that she might have the least to lose from your legacy? All right. Leave us.",
    ),
    "cmp_got_robb_edmure": (
        "It's not about honor. Your orders were to march north and cut him off. I followed an instinct. — What value was the bridge? The Mountain was camping across the valley from it. — Is he there now? — Of course not. We drove his scouts away. He could not outrun us.",
        "It's not about courage. Your instructions were to hold the castle till winter. I saw a weakness. — What value was the village? The Mountain was marching along the hillside near it. — Is he there now? — Probably not. We burned the bridge behind him. He could not find us.",
    ),
    "cmp_office_still_have_a_job": (
        "You have a choice. Frankly, you have a job because Ryan and Pam are leaving our team as interns. Wait, what? How is that going to help? It's going to help very quickly because Pam and Ryan are handing back a list of leads from Michael Scott Paper Company. — I mean, the leads you bought from us.",
        "You have a desk. Honestly, you have a job because Ryan and Pam are staying on with us as managers. Wait, what? How is that going to pay? It's going to pay very easily because Pam and Ryan are signing up a bunch of vendors for Michael Scott Paper Company. — I mean, the accounts you lost to us.",
    ),
    "cmp_b99_drum_roll": (
        "Drum roll, please. That's your drum roll? When a rhythm isn't requested, any sensible person would default to presto. Well, it's awful, and you broke a nice desk.",
        "Drum roll, please. That's your drum roll? When a volume isn't mentioned, any trained musician would default to piano. Well, it's boring, and you skipped the best part.",
    ),
    "cmp_b99_store_robbery": (
        "Pull it together, man. Okay, so the shop was robbed about four hours ago. They took mostly watches, phones, and speakers. I'd like a list of all your customers who ever asked about the vault. I'd also like to apologize for my captain. His neighbors didn't give him enough quiet.",
        "Calm it down, man. Okay, so the warehouse was hit about ten minutes ago. They took mostly monitors, cables, and printers. I'd like a list of all your managers who ever held keys to the office. I'd also like to apologize for my partner. His teachers didn't give him enough homework.",
    ),
    "cmp_modern_family_shopping": (
        "Oh, there you are. I thought you'd left already. Oh, I'm sorry. I may have spent a few minutes testing out a recliner. Where do we stand? — I think we have everything. Except the dinosaur lamp for Lily. Okay, great. I'll meet you outside.",
        "Oh, there you are. I thought you'd gone upstairs. Oh, I'm sorry. I may have taken ten minutes picking out a mattress. How are we doing? — I think we got almost everything. Except the butterfly pillow for Lily. Okay, cool. I'll wait by the car.",
    ),
    "cmp_modern_family_phil_day": (
        "Hey kids, how was your week? I already knew the answer to that. I'd had kind of a quiet morning driving around fixing everyone's sprinklers. I started by going to see my neighbor, Stavros the baker. I just wanted to invite you to the barbecue. — Well, thank you. — Yeah, I baked you some muffins, by the way.",
        "Hey kids, how was school today? I wasn't sure about that answer. I'd had kind of a wild afternoon running around answering everyone's calls. I started by going to visit my cousin, Stavros the barber. I just wanted to welcome you to the street. — Well, thanks. — Yeah, I brought you some coffee, by the way.",
    ),
    "cmp_seinfeld_puffy_shirt": (
        "See, I'm glad I washed it. It's awesome. Look at it, it's gorgeous. Kramer, why am I supposed to buy this? I can't buy this. Hey, this fits better than anything you own. You know, in two weeks' time, everybody's going to be wearing the cowboy look.",
        "See, I'm glad I steamed it. It's stunning. Look at it, it's brilliant. Kramer, where am I going to wear this? I won't wear this. Hey, this costs less than anything you own. You know, in six months' time, everybody's going to be wearing the sailor look.",
    ),
    "cmp_seinfeld_clicked": (
        "You've been keeping her a secret. You must really miss her. Oh, Jerry, the minute I met this girl, we just laughed. She's got such a warm smile. Her cheeks, her chin, her ears. We know what a smile looks like.",
        "You've been avoiding us all week. You must really love her. Oh, Jerry, the second I called this girl, we just talked. She's got such a bright voice. Her tone, her laugh, her words. We know what a voice sounds like.",
    ),
    "cmp_himym_boy_scout": (
        "Guys, guys, guys, this blackout is serious. Luckily, you are living with a former Boy Scout, and a Boy Scout is always what? Lost in woods? Selling cookies? Camping in the yard with his dad? A Boy Scout is always ready. Ready for anything.",
        "Guys, guys, guys, this blizzard is dangerous. Luckily, you are hanging out with an Eagle Scout, and a Boy Scout is always what? Too polite? Tying knots? Eating dinner with his mom? A Boy Scout is always brave. Brave during hurricanes.",
    ),
    "cmp_friends_love_toast": (
        "E is for how genuinely thrilled I feel that you two moved in together. And that one day you might elope.",
        "E is for how totally shocked I feel that you two are still together. And that one day you might move away.",
    ),
    "cmp_lion_king_kingdom": (
        "Look, Simba. Everything the river reaches is our kingdom. A king's time as leader comes and goes like the wind. One day, Simba, the moon will set on my time here, and will rise with you as the new king. Everything the river reaches? What about that rocky valley? That's outside our trails. You must never hunt there, Simba.",
        "Look, Simba. Everything the mountain shades is our kingdom. A king's reign as ruler waxes and wanes like the tide. One day, Simba, the sun will fade on my watch here, and will shine with you as the new king. Everything the sun touches? What about that grassy meadow? That's near our borders. You should always guard there, Simba.",
    ),
    "cmp_lion_king_circle_of_life": (
        "Everything you hear moves together in a fragile rhythm. As king, you need to protect that rhythm and study all the creatures, from the tiny beetle to the running gazelle. Dad, don't we chase the gazelle? Yes, Simba, but let me show you. When we rest, our tracks return to the dust, and the gazelle crosses the plains. And so we are all guided by the great laws of the wild.",
        "Everything you see lives together in a quiet harmony. As king, you need to defend that harmony and feed all the creatures, from the creeping spider to the leaping zebra. Dad, don't we hunt the zebra? No, Simba, let me explain. When we leave, our dens become the shade, and the zebra sleeps in the shade. And so we are all linked inside the great story of the pride.",
    ),
    "cmp_nemo_shark_pledge": (
        "Right then. The session has officially come to order. Let us all read the promise. I am a gentle shark, not a hungry ocean hunter. If I am to earn this trust, I must first calm myself. Fish are neighbors, not dinner.",
        "All right. The club has officially come to order. Let us all speak the oath. I am a friendly shark, not a reckless reef monster. If I am to keep this peace, I must first train myself. Fish are partners, not prey.",
    ),
    "cmp_spiderverse_leap_of_faith": (
        "I see this talent in you. It's wonderful. Whatever you decide to build with it, you'll be fine. Our family doesn't hide from trouble. You're the strongest of all of us, Miles. How do I prove I'm Spider-Man? — You can't. That's all it is, Miles. A test of nerve.",
        "I see this fire in you. It's incredible. Wherever you choose to go with it, you'll be safe. Our family doesn't quit on people. You're the brightest of all of us, Miles. When do I feel like Spider-Man? — Tomorrow. That's all it is, Miles. A matter of time.",
    ),
    "cmp_shrek_do_the_roar": (
        "Excuse me, Mr. Shrek, could you do that funny dance of yours for my boy? He's a huge, huge fan. Do the dance. You know, I'd rather not. It's my wife's anniversary dinner. Uh, honey, why don't you go check on the pie? — Sure. — And don't forget the napkins.",
        "Pardon me, Mr. Shrek, could you do that scary face of yours for my kid? He's a big, big fan. Make the face. You know, I really shouldn't. It's my kids' graduation party. Uh, honey, why don't you go check on the punch? — Okay. — And don't forget the balloons.",
    ),
    "cmp_frozen_sky_is_awake": (
        "Elsa! Get up! Get up! Get up! Anna, go back to bed. I just won't. The snow is falling, so I'm ready, so we have to skate. Go skate by yourself.",
        "Elsa! Wake up! Come on! Wake up! Anna, stay in your room. I can't sleep. The sun is shining, so I'm hungry, so we have to eat. Go eat by yourself.",
    ),
    "cmp_spongebob_krabby_patty": (
        "Nice try, Squidward. Everyone orders Krabby Patties. Yeah, well, except me. — You know what they say: the only people who avoid a Krabby Patty have never smelled one. That's right. Never bought one. Never will. Well, you've got to buy one right now. No wonder you're always so grumpy.",
        "Funny joke, Squidward. Everyone craves Krabby Patties. Yeah, well, not today. — You know what we say: the only folks who hate a Krabby Patty have only eaten one. That's me. Only tried one. Never again. Well, you've got to cook one right now. No wonder you're always so exhausted.",
    ),
    "cmp_spongebob_shell_city": (
        "Listen, you guys, the road to Shell City is super crowded. There's sharks, pirates, and bandits everywhere. And what's worse, there's a giant octopus who guards the harbor of the city and traps any lost sea creatures. Don't let him spot you, because if he does, he'll lock you inside his cave and you'll never swim home again.",
        "Listen, my friends, the trail to Shell City is totally frozen. There's storms, whirlpools, and boulders everywhere. And what's worse, there's a metal dragon who patrols the gates of the city and chases brave sea creatures. Don't let him hear you, because if he does, he'll drag you down to his ship and you'll never find the crown.",
    ),
    "cmp_avatar_sozin_comet": (
        "But that happened fifty years ago. What does the eclipse have to do with the truce now? Listen closely. Sozin's Comet will vanish by the start of this winter, and Fire Lord Ozai will use its heat to end the siege once and for all. If he fails, even the Avatar won't be able to save the capital of the world. Aang, you must confront the Fire Lord after the comet passes.",
        "But that happened two centuries ago. What does the comet have to do with our journey now? Listen carefully. Sozin's Comet will arrive by the middle of this autumn, and Fire Lord Ozai will steal its flame to rebuild the fleet once and for all. If he wins, even the spirits won't be able to restore peace to the nations. Aang, you must escape the Fire Lord before the comet returns.",
    ),
    "cmp_avatar_enemy_birds": (
        "Nice try with the fog trick, but next time let's disguise ourselves as the kind of cloud that knows how to stay off the ground. Yeah, we wouldn't want a guard to hear us laughing up here and shoot us down. Hey, we're in enemy airspace. Those are enemy scouts.",
        "Great work with the cloud cover, but next time let's pretend to be the kind of storm that knows how to move much faster. Yeah, we wouldn't want a hawk to see us flying up there and follow us home. Hey, we're over enemy mountains. Those are enemy hawks.",
    ),
    "cmp_tangled_satchel": (
        "So what do you want with my crown? To hide it? Trade it? — No! Listen, the only thing I want to do with your crown is to get away from it. Seriously.",
        "So what do you want with my tower? To rob it? Burn it? — No! Listen, the only thing I want to do with your hair is to climb down from it. Honestly.",
    ),
    "cmp_kung_fu_panda_destiny": (
        "You were never chosen to be the Dragon Warrior. That was not my choice! Not your choice? Who filled my mind with stories? Who pushed me to fight until my knuckles bled? Who stole away my victory?",
        "You were not ready to be the Dragon Warrior. That was not my doing! Not your doing? Who filled my heart with pride? Who forced me to climb until my spirit broke? Who promised me my destiny?",
    ),
    "cmp_lego_batman_gotham": (
        "However, despite all the brave work Batman has done for us, Gotham City is still the most expensive city in the world. He hasn't stopped Riddler. He hasn't stopped Penguin, or Scarecrow, or Two-Face, or any of Gotham's other crooks. He's too slow at his job. — Including the Joker. — She's got a really good point.",
        "However, despite all the hard work Batman has done for us, Gotham City is still the most chaotic city on the map. He hasn't caught Freeze. He hasn't caught Bane, or Poison Ivy, or Clayface, or any of Gotham's other gangs. He's not trying at his job. — Especially the Joker. — She's making way too much sense.",
    ),
    "cmp_rick_morty_science": (
        "Listen, Morty, I hate to tell you this, but what people call luck is just a random pattern that tricks humans into hoping. It starts bright, Morty, then it quickly dies, leaving you trapped in a boring routine. I tried it. Your sister is going to try it. Leave the cycle, Morty. Walk away. Focus on portals.",
        "Listen, Morty, I hate to ruin it for you, but what people call fate is just a biological habit that forces people to settle. It feels real, Morty, then it quietly fades, leaving you stuck in a tiny apartment. I lived it. Your neighbors are going to live it. Break the habit, Morty. Look ahead. Focus on physics.",
    ),
}
