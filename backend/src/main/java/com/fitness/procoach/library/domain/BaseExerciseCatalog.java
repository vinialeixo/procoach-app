package com.fitness.procoach.library.domain;

import java.util.List;

/**
 * Catálogo base curado de exercícios para novos coaches (Issue #194).
 * Framework-agnostic (sem anotações Spring/JPA).
 *
 * <p>Contém 50 exercícios cobrindo os principais grupos musculares e equipamentos,
 * com conteúdo mínimo obrigatório preenchido (nome, grupos musculares, equipamento
 * e execução). É usado no seed idempotente por coach.</p>
 */
public final class BaseExerciseCatalog {

	private BaseExerciseCatalog() {
	}

	public record BaseExerciseTemplate(
			String name,
			List<MuscleGroup> muscleGroups,
			Equipment equipment,
			String execution) {
	}

	private static final List<BaseExerciseTemplate> EXERCISES = List.of(
			// PEITO (6)
			new BaseExerciseTemplate(
					"Supino Reto com Barra",
					List.of(MuscleGroup.PEITO, MuscleGroup.TRICEPS, MuscleGroup.OMBROS),
					Equipment.BARRA_LIVRE,
					"Deite no banco horizontal com escápulas retraídas e pés firmes no chão. Desça a barra de forma controlada até tocar a linha média do peitoral e empurre de volta até a extensão dos cotovelos."),
			new BaseExerciseTemplate(
					"Supino Inclinado com Halteres",
					List.of(MuscleGroup.PEITO, MuscleGroup.OMBROS, MuscleGroup.TRICEPS),
					Equipment.HALTERES,
					"No banco inclinado a 30–45°, segure os halteres alinhados ao peitoral superior com cotovelos em leve adução (~45°). Empurre para cima convergindo suavemente sem bater os halteres e desça com controle."),
			new BaseExerciseTemplate(
					"Supino Declinado com Barra",
					List.of(MuscleGroup.PEITO, MuscleGroup.TRICEPS),
					Equipment.BARRA_LIVRE,
					"Prenda as pernas no banco declinado, mantenha escápulas estáveis e desça a barra até a porção inferior do peitoral. Empurre de volta mantendo os punhos neutros."),
			new BaseExerciseTemplate(
					"Crucifixo no Crossover",
					List.of(MuscleGroup.PEITO),
					Equipment.CROSSOVER,
					"Posicione as polias na altura dos ombros, dê um passo à frente com tronco levemente inclinado e cotovelos semiflexionados. Aproxime as mãos à frente do peito e retorne alongando o peitoral com controle."),
			new BaseExerciseTemplate(
					"Supino na Máquina Articulada",
					List.of(MuscleGroup.PEITO, MuscleGroup.TRICEPS),
					Equipment.MAQUINA,
					"Ajuste o assento para que as manoplas fiquem na linha média do peitoral. Mantenha costas apoiadas, empurre até quase estender totalmente os cotovelos e retorne de forma controlada."),
			new BaseExerciseTemplate(
					"Flexão de Braços",
					List.of(MuscleGroup.PEITO, MuscleGroup.TRICEPS, MuscleGroup.OMBROS, MuscleGroup.ABDOMEN),
					Equipment.PESO_CORPORAL,
					"Com mãos ligeiramente mais afastadas que os ombros e corpo alinhado da cabeça aos calcanhares, desça o peito próximo ao solo mantendo o core ativado e empurre de volta."),

			// COSTAS (7)
			new BaseExerciseTemplate(
					"Puxada Frontal na Polia",
					List.of(MuscleGroup.COSTAS, MuscleGroup.BICEPS),
					Equipment.POLIA,
					"Segure a barra com pegada pronada um pouco além da largura dos ombros. Puxe a barra em direção à parte superior do peito deprimindo e retraindo as escápulas, e retorne estendendo os braços com controle."),
			new BaseExerciseTemplate(
					"Barra Fixa Pronada",
					List.of(MuscleGroup.COSTAS, MuscleGroup.BICEPS, MuscleGroup.ANTEBRACO),
					Equipment.PESO_CORPORAL,
					"Pendure-se na barra com pegada pronada acima da largura dos ombros. Puxe o corpo até o queixo ultrapassar a barra mantendo o tronco estável e desça de forma controlada."),
			new BaseExerciseTemplate(
					"Remada Curvada com Barra",
					List.of(MuscleGroup.COSTAS, MuscleGroup.BICEPS, MuscleGroup.LOMBAR),
					Equipment.BARRA_LIVRE,
					"Com joelhos semiflexionados e tronco inclinado à frente mantendo a coluna neutra, puxe a barra em direção ao abdômen retraindo as escápulas e desça sem perder a postura."),
			new BaseExerciseTemplate(
					"Remada Unilateral com Halter",
					List.of(MuscleGroup.COSTAS, MuscleGroup.BICEPS),
					Equipment.HALTERES,
					"Apoie um joelho e a mão do mesmo lado no banco, mantendo a coluna neutra. Puxe o halter em direção ao quadril conduzindo pelo cotovelo e retorne alongando o grande dorsal."),
			new BaseExerciseTemplate(
					"Remada Baixa na Polia (Triângulo)",
					List.of(MuscleGroup.COSTAS, MuscleGroup.BICEPS),
					Equipment.POLIA,
					"Sente-se com coluna ereta e pés apoiados na plataforma. Puxe o triângulo em direção à linha do umbigo aproximando as escápulas e retorne controlando o peso sem balançar o tronco."),
			new BaseExerciseTemplate(
					"Remada Articulada na Máquina",
					List.of(MuscleGroup.COSTAS, MuscleGroup.BICEPS),
					Equipment.MAQUINA,
					"Apoie o peito no encosto, segure as manoplas e puxe os cotovelos para trás contraindo o meio das costas. Retorne suavemente sem soltar a tensão."),
			new BaseExerciseTemplate(
					"Pulldown com Braços Estendidos na Polia",
					List.of(MuscleGroup.COSTAS),
					Equipment.POLIA,
					"Em pé diante da polia alta, segure a barra reta ou corda com cotovelos quase estendidos. Leve a barra até a frente das coxas usando os dorsais e retorne até a linha dos ombros."),

			// OMBROS (5)
			new BaseExerciseTemplate(
					"Desenvolvimento com Halteres Sentado",
					List.of(MuscleGroup.OMBROS, MuscleGroup.TRICEPS),
					Equipment.HALTERES,
					"Sentado no banco com encosto vertical, posicione os halteres na altura das orelhas com cotovelos ligeiramente à frente do tronco. Empurre acima da cabeça e desça de forma controlada."),
			new BaseExerciseTemplate(
					"Desenvolvimento Militar com Barra",
					List.of(MuscleGroup.OMBROS, MuscleGroup.TRICEPS, MuscleGroup.ABDOMEN),
					Equipment.BARRA_LIVRE,
					"Em pé com pés na largura dos ombros e core contraído, empurre a barra da linha da clavícula para cima da cabeça sem hiperestender a lombar, retornando com controle."),
			new BaseExerciseTemplate(
					"Elevação Lateral com Halteres",
					List.of(MuscleGroup.OMBROS),
					Equipment.HALTERES,
					"Em pé com tronco firme e cotovelos levemente flexionados, eleve os halteres lateralmente até a linha dos ombros (plano escapular) e desça lentamente."),
			new BaseExerciseTemplate(
					"Elevação Frontal com Halteres",
					List.of(MuscleGroup.OMBROS),
					Equipment.HALTERES,
					"Com os halteres à frente das coxas e cotovelos semiflexionados, eleve os braços à frente até a altura dos ombros mantendo o tronco imóvel e retorne com controle."),
			new BaseExerciseTemplate(
					"Face Pull na Polia com Corda",
					List.of(MuscleGroup.OMBROS, MuscleGroup.COSTAS, MuscleGroup.TRAPECIO),
					Equipment.POLIA,
					"Com a polia na altura do rosto, puxe a corda em direção à testa abrindo os cotovelos e realizando rotação externa dos ombros. Retorne mantendo controle escapular."),

			// BICEPS (4)
			new BaseExerciseTemplate(
					"Rosca Direta com Barra",
					List.of(MuscleGroup.BICEPS, MuscleGroup.ANTEBRACO),
					Equipment.BARRA_LIVRE,
					"Em pé com cotovelos próximos ao tronco e pegada supinada, flexione os cotovelos levando a barra até a altura do peito sem balançar a lombar e desça devagar."),
			new BaseExerciseTemplate(
					"Rosca Alternada com Halteres",
					List.of(MuscleGroup.BICEPS),
					Equipment.HALTERES,
					"Em pé ou sentado, flexione um braço de cada vez realizando supinação do antebraço durante a subida. Desça de forma controlada antes de alternar."),
			new BaseExerciseTemplate(
					"Rosca Martelo com Halteres",
					List.of(MuscleGroup.BICEPS, MuscleGroup.ANTEBRACO),
					Equipment.HALTERES,
					"Segure os halteres com pegada neutra (palmas voltadas uma para a outra) e flexione os cotovelos mantendo os braços estáveis junto ao corpo."),
			new BaseExerciseTemplate(
					"Rosca Scott na Máquina",
					List.of(MuscleGroup.BICEPS),
					Equipment.MAQUINA,
					"Apoie a parte posterior dos braços no banco Scott com ombros relaxados. Flexione os cotovelos contraindo o bíceps no topo e desça sem hiperestender a articulação."),

			// TRICEPS (4)
			new BaseExerciseTemplate(
					"Tríceps Pulley com Corda",
					List.of(MuscleGroup.TRICEPS),
					Equipment.POLIA,
					"Com cotovelos fixos junto ao tronco na polia alta, estenda os antebraços afastando as pontas da corda no final do movimento e retorne até cerca de 90°."),
			new BaseExerciseTemplate(
					"Tríceps Testa com Barra",
					List.of(MuscleGroup.TRICEPS),
					Equipment.BARRA_LIVRE,
					"Deitado no banco horizontal, mantenha os braços perpendiculares ao tronco e flexione apenas os cotovelos levando a barra em direção à testa. Estenda de volta com controle."),
			new BaseExerciseTemplate(
					"Tríceps Francês com Halter",
					List.of(MuscleGroup.TRICEPS),
					Equipment.HALTERES,
					"Sentado ou em pé, segure um halter acima da cabeça com as duas mãos. Flexione os cotovelos descendo o peso atrás da nuca mantendo-os apontados para cima e estenda novamente."),
			new BaseExerciseTemplate(
					"Mergulho em Paralelas / Banco",
					List.of(MuscleGroup.TRICEPS, MuscleGroup.PEITO, MuscleGroup.OMBROS),
					Equipment.BANCO,
					"Apoie as mãos firmemente na borda do banco ou barras paralelas, desça o corpo flexionando os cotovelos até cerca de 90° e empurre de volta estendendo os braços."),

			// QUADRICEPS (6)
			new BaseExerciseTemplate(
					"Agachamento Livre com Barra",
					List.of(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEOS, MuscleGroup.LOMBAR),
					Equipment.BARRA_LIVRE,
					"Posicione a barra sobre o trapézio, pés na largura dos ombros com pontas levemente abertas. Agache flexionando quadris e joelhos mantendo a coluna neutra até ao menos a paralela e suba empurrando o solo."),
			new BaseExerciseTemplate(
					"Leg Press 45°",
					List.of(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEOS),
					Equipment.MAQUINA,
					"Apoie lombar e quadril firmemente no encosto e posicione os pés na plataforma na largura dos ombros. Desça a plataforma com controle sem tirar o sacro do banco e empurre sem travar os joelhos."),
			new BaseExerciseTemplate(
					"Cadeira Extensora",
					List.of(MuscleGroup.QUADRICEPS),
					Equipment.MAQUINA,
					"Ajuste o encosto para alinhar o joelho ao eixo da máquina e o rolo sobre a parte anterior do tornozelo. Estenda os joelhos contraindo o quadríceps no topo e desça lentamente."),
			new BaseExerciseTemplate(
					"Agachamento Búlgaro com Halteres",
					List.of(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEOS),
					Equipment.HALTERES,
					"Apoie o dorso do pé de trás em um banco e dê um passo à frente. Desça o joelho traseiro em direção ao solo mantendo o tronco estável e suba empurrando pelo pé da frente."),
			new BaseExerciseTemplate(
					"Agachamento no Smith",
					List.of(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEOS),
					Equipment.SMITH,
					"Posicione a barra nos ombros com os pés ligeiramente à frente da linha da barra. Desça de forma controlada mantendo o tronco alinhado e empurre de volta."),
			new BaseExerciseTemplate(
					"Afundo (Passada) com Halteres",
					List.of(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEOS, MuscleGroup.POSTERIOR_DE_COXA),
					Equipment.HALTERES,
					"Com um halter em cada mão, dê um passo à frente flexionando ambos os joelhos até próximo de 90°, mantendo o tronco ereto. Retorne à posição inicial e alterne as pernas."),

			// POSTERIOR DE COXA (4)
			new BaseExerciseTemplate(
					"Levantamento Terra Romeno (RDL) com Barra",
					List.of(MuscleGroup.POSTERIOR_DE_COXA, MuscleGroup.GLUTEOS, MuscleGroup.LOMBAR),
					Equipment.BARRA_LIVRE,
					"Com joelhos semiflexionados e coluna neutra, projete o quadril para trás deslizando a barra próxima às coxas até sentir bom alongamento nos posteriores. Retorne estendendo o quadril."),
			new BaseExerciseTemplate(
					"Mesa Flexora",
					List.of(MuscleGroup.POSTERIOR_DE_COXA),
					Equipment.MAQUINA,
					"Deite de bruços com o eixo do joelho alinhado à máquina e quadril firme no banco. Flexione os joelhos levando o rolo em direção aos glúteos e retorne devagar."),
			new BaseExerciseTemplate(
					"Cadeira Flexora",
					List.of(MuscleGroup.POSTERIOR_DE_COXA),
					Equipment.MAQUINA,
					"Ajuste o apoio sobre as coxas para estabilizar o quadril. Flexione os joelhos puxando o rolo para baixo até a amplitude máxima confortável e retorne com controle."),
			new BaseExerciseTemplate(
					"Stiff com Halteres",
					List.of(MuscleGroup.POSTERIOR_DE_COXA, MuscleGroup.GLUTEOS, MuscleGroup.LOMBAR),
					Equipment.HALTERES,
					"Segure os halteres à frente das coxas com joelhos quase estendidos e coluna neutra. Incline o tronco projetando o quadril para trás e retorne contraindo posteriores e glúteos."),

			// GLUTEOS (4)
			new BaseExerciseTemplate(
					"Elevação Pélvica com Barra (Hip Thrust)",
					List.of(MuscleGroup.GLUTEOS, MuscleGroup.GLUTEO_MAXIMO, MuscleGroup.POSTERIOR_DE_COXA),
					Equipment.BARRA_LIVRE,
					"Apoie a parte inferior das escápulas no banco com a barra acolchoada sobre o quadril e pés firmes no chão. Eleve o quadril até alinhar tronco e coxas contraindo forte os glúteos no topo."),
			new BaseExerciseTemplate(
					"Cadeira Abdutora",
					List.of(MuscleGroup.GLUTEOS, MuscleGroup.GLUTEO_MEDIO, MuscleGroup.ABDUTORES),
					Equipment.MAQUINA,
					"Sentado com costas apoiadas e pés nos suportes, afaste as coxas contra a resistência controlando a abertura e o fechamento sem usar impulso."),
			new BaseExerciseTemplate(
					"Coice na Polia (Extensão de Quadril)",
					List.of(MuscleGroup.GLUTEOS, MuscleGroup.GLUTEO_MAXIMO),
					Equipment.POLIA,
					"Com a tornozeleira presa à polia baixa e tronco ligeiramente inclinado apoiado, estenda o quadril levando a perna para trás sem arquear a lombar e retorne com controle."),
			new BaseExerciseTemplate(
					"Kettlebell Swing",
					List.of(MuscleGroup.GLUTEOS, MuscleGroup.POSTERIOR_DE_COXA, MuscleGroup.LOMBAR),
					Equipment.KETTLEBELL,
					"Com pés além da largura dos ombros, faça a dobradiça de quadril levando o kettlebell entre as pernas e impulsione explosivamente o quadril à frente elevando o peso até a altura do peito."),

			// PANTURRILHA (3)
			new BaseExerciseTemplate(
					"Panturrilha em Pé na Máquina",
					List.of(MuscleGroup.PANTURRILHA),
					Equipment.MAQUINA,
					"Apoie a ponta dos pés no degrau com joelhos estendidos. Desça os calcanhares alongando ao máximo e eleve até a ponta dos pés com breve pausa no topo."),
			new BaseExerciseTemplate(
					"Panturrilha Sentado na Máquina",
					List.of(MuscleGroup.PANTURRILHA),
					Equipment.MAQUINA,
					"Sentado com o apoio sobre a parte distal das coxas e joelhos a 90°, eleve os calcanhares contraindo o sóleo e desça lentamente até o alongamento completo."),
			new BaseExerciseTemplate(
					"Panturrilha no Leg Press",
					List.of(MuscleGroup.PANTURRILHA),
					Equipment.MAQUINA,
					"Apoie apenas a ponta dos pés na borda inferior da plataforma do leg press com joelhos quase estendidos. Empurre com os tornozelos e retorne alongando com controle."),

			// ABDOMEN (4)
			new BaseExerciseTemplate(
					"Prancha Isométrica",
					List.of(MuscleGroup.ABDOMEN, MuscleGroup.LOMBAR),
					Equipment.PESO_CORPORAL,
					"Apoie antebraços e pontas dos pés no solo mantendo corpo alinhado da cabeça aos calcanhares. Contraia abdômen e glúteos evitando queda ou elevação excessiva do quadril."),
			new BaseExerciseTemplate(
					"Abdominal Supra no Solo",
					List.of(MuscleGroup.ABDOMEN),
					Equipment.PESO_CORPORAL,
					"Deitado em decúbito dorsal com joelhos flexionados, flexione a coluna torácica tirando as escápulas do solo enquanto expira e retorne lentamente sem puxar o pescoço."),
			new BaseExerciseTemplate(
					"Abdominal Infra na Barra Fixa (Elevação de Joelhos)",
					List.of(MuscleGroup.ABDOMEN),
					Equipment.PESO_CORPORAL,
					"Pendurado na barra fixa com tronco estável, eleve os joelhos em direção ao peito realizando leve retroversão pélvica e desça sem balançar o corpo."),
			new BaseExerciseTemplate(
					"Abdominal Crunch na Polia Alta",
					List.of(MuscleGroup.ABDOMEN),
					Equipment.POLIA,
					"Ajoelhado diante da polia alta segurando a corda próxima à cabeça, flexione a coluna aproximando as costelas da pelve com quadril fixo e retorne controlando a carga."),

			// COMPLEMENTARES: TRAPECIO, LOMBAR, ANTEBRACO (3)
			new BaseExerciseTemplate(
					"Encolhimento de Ombros com Halteres",
					List.of(MuscleGroup.TRAPECIO),
					Equipment.HALTERES,
					"Em pé com um halter em cada mão ao lado do corpo e braços estendidos, eleve os ombros em direção às orelhas, segure brevemente no topo e desça lentamente."),
			new BaseExerciseTemplate(
					"Hiperextensão Lombar no Banco Romano",
					List.of(MuscleGroup.LOMBAR, MuscleGroup.GLUTEOS, MuscleGroup.POSTERIOR_DE_COXA),
					Equipment.BANCO,
					"Ajuste o apoio abaixo da crista ilíaca, flexione o tronco à frente mantendo a coluna neutra e estenda até o alinhamento do corpo sem hiperestender a lombar."),
			new BaseExerciseTemplate(
					"Rosca Punho com Barra",
					List.of(MuscleGroup.ANTEBRACO),
					Equipment.BARRA_LIVRE,
					"Sentado com antebraços apoiados sobre as coxas e palmas voltadas para cima, desça a barra até a ponta dos dedos e flexione os punhos contraindo os flexores do antebraço.")
	);

	public static List<BaseExerciseTemplate> exercises() {
		return EXERCISES;
	}
}
