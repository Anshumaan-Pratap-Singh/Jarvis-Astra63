package dev.jarvis.astra63.core.hearing

/**
 * Names that every recogniser knows how to write: the first names that are the most frequent in the English-speaking world,
 * and well-known places, companies and languages. The first 600 come from the United States census of 1990.
 */
internal val COMMON_NAMES: Set<String> = """
james john robert michael mary william david richard charles joseph thomas patricia linda christopher barbara daniel paul mark
elizabeth jennifer donald george maria kenneth susan steven edward margaret brian dorothy ronald anthony lisa kevin nancy karen
betty helen jason matthew gary timothy sandra jose larry jeffrey donna frank carol ruth scott eric stephen andrew sharon michelle
laura sarah kimberly deborah jessica raymond shirley cynthia angela melissa brenda amy gregory anna joshua jerry virginia rebecca
kathleen pamela dennis martha debra amanda stephanie walter patrick carolyn christine peter marie janet catherine harold frances
douglas henry joyce ann diane alice julie carl heather teresa gloria doris arthur ryan roger evelyn joe juan jean jack cheryl
albert mildred katherine jonathan terry justin gerald keith samuel joan ashley willie judith rose janice kelly ralph lawrence
nicole judy nicholas christina roy kathy theresa benjamin beverly denise bruce brandon tammy adam irene harry fred jane wayne lori
billy steve louis rachel jeremy marilyn aaron andrea kathryn randy howard eugene sara louise carlos jacqueline anne wanda russell
julia bonnie bobby victor ruby tina lois phyllis norma paula martin diana annie ernest todd phillip lillian jesse robin peggy
emily crystal craig gladys rita alan dawn shawn florence connie tracy sean philip edna clarence chris tiffany johnny carmen rosa
earl cindy jimmy tony danny bryan antonio mike luis grace stanley leonard wendy nathan dale manuel victoria rodney curtis edith
sherry kim sylvia norman josephine thelma sheila shannon ethel allen marjorie ellen elaine marvin carrie charlotte vincent glenn
travis monica jeffery jeff esther pauline jacob emma chad juanita rhonda melvin lee anita alfred hazel kyle francis amber eva
bradley debbie jesus herbert leslie frederick april ray lucille jamie clara joel joanne eleanor valerie danielle edwin megan
alicia suzanne michele gail don eddie bertha veronica jill darlene ricky geraldine erin troy randall lauren cathy joann sally lynn
lorraine barry regina alexander erica beatrice dolores bernice bernard audrey yvonne mario leroy june annette samantha marcus
francisco theodore micheal clifford oscar miguel marion dana stacy renee ana vivian jim jay ida tom roberta holly brittany melanie
yolanda loretta jon jeanette calvin alex laurie ronnie katie tommy lloyd leon derek bill vanessa sue kristen alma warren elsie
beth vicki jeanne jerome darrell tara rosemary floyd carla leo terri eileen alvin wesley tim jorge greg gordon dean pedro lucy
gertrude dustin derrick tonya stacey ella dan zachary wilma lewis kristin gina vera natalie jessie corey agnes vernon roberto
maurice herman charlene bessie delores clyde pearl melinda hector glen arlene shane ricardo tamara sam maureen colleen allison
rick lester joy georgia constance ramon marcia lillie jackie claudia charlie brent tyler tanya nellie minnie gilbert marlene heidi
glenda marc gene viola marian lydia courtney stella caroline reginald dora jo vickie ruben brett angel rafael nathaniel mattie
milton edgar raul maxine irma myrtle marsha mabel chester cecil ben lena franklin duane christy patsy deanna andre hilda gwendolyn
elmer nora jennie gabriel brad ron roland nina mitchell margie leah harvey cassandra arnold priscilla penny naomi kay jared carole
olga brandy tracey leona karl dianne billie adrian sonia jenny felicia erik cory claude darryl velma neil miriam becky violet
kristina javier fernando clinton christian bobbie tyrone toni ted mathew lonnie darren misty mae lance julio cody sherri shelly
ramona kurt daisy nelson katrina erika claire allan lindsey lindsay hugh guy clayton sheryl max margarita guadalupe geneva dwayne
belinda jimmie felix faye dwight cora armando sabrina natasha isabel everett ada wallace marguerite jordan ian hattie harriet
sandy rosie molly kristi ken joanna jaime iris cecilia brandi bob blanche eunice casey angie alfredo lynda ivan inez dave alberto
sidney madeline julian johnnie byron oliver isla amelia olivia ava freya poppy sophie sophia lily mia isabella lucas noah logan
archie alfie theo finn callum liam connor jade zoe chloe abigail hannah ellie imogen phoebe toby hugo dylan ethan owen gavin
graham nigel trevor clive colin duncan stuart fiona gemma kirsty england scotland wales ireland britain europe africa asia america
london paris berlin madrid rome milan dublin manchester birmingham leeds liverpool bristol oxford cambridge china japan india
korea canada mexico brazil spain france italy germany greece turkey poland sweden norway denmark finland russia egypt kenya
nigeria iran iraq israel dubai boston chicago texas california google apple amazon netflix spotify youtube facebook instagram
twitter whatsapp tesla uber tesco asda aldi lidl boots android windows microsoft sony nike lego bbc christmas easter diwali
ramadan eid plato brahma jarvis shiva greek latin french spanish german italian hindi chinese japanese
""".split(Regex("\\s+")).filterTo(HashSet()) { it.isNotEmpty() }
