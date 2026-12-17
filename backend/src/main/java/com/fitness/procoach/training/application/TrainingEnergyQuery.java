package com.fitness.procoach.training.application;

import com.fitness.procoach.training.domain.model.ActivityBlock;
import com.fitness.procoach.training.domain.model.ActivityEnergyExpenditure;
import com.fitness.procoach.training.domain.model.Training;
import com.fitness.procoach.training.domain.model.TrainingPlan;
import com.fitness.procoach.training.domain.repository.TrainingPlanRepository;
import com.fitness.procoach.training.domain.repository.TrainingRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Fachada pública do módulo {@code training} para consulta de gasto energético
 * estimado de treino por METs (T-117 / #259).
 *
 * <p>Consumida pelo módulo {@code nutrition} respeitando as fronteiras do Spring
 * Modulith (nenhum tipo de {@code training.domain} vaza na assinatura pública).</p>
 */
@Service
public class TrainingEnergyQuery {

	private static final int DEFAULT_STRENGTH_DURATION_MINUTES = 60;

	private final TrainingPlanRepository trainingPlanRepository;
	private final TrainingRepository trainingRepository;

	public TrainingEnergyQuery(TrainingPlanRepository trainingPlanRepository, TrainingRepository trainingRepository) {
		this.trainingPlanRepository = trainingPlanRepository;
		this.trainingRepository = trainingRepository;
	}

	/**
	 * Estima o gasto energético semanal e médio diário (bruto e líquido) a partir
	 * da versão mais recente do plano de treino do atleta. Retorna {@link TrainingEnergySummary#ZERO}
	 * quando o atleta não possui plano/sessões ativas ou o peso informado é inválido.
	 */
	public TrainingEnergySummary estimateForAthlete(UUID athleteId, BigDecimal weightKg) {
		if (athleteId == null || weightKg == null || weightKg.signum() <= 0) {
			return TrainingEnergySummary.ZERO;
		}
		Optional<TrainingPlan> latestPlan = trainingPlanRepository.findLatestVersionByAthleteId(athleteId);
		if (latestPlan.isEmpty() || latestPlan.get().isDeleted()) {
			return TrainingEnergySummary.ZERO;
		}
		List<Training> sessions = trainingRepository.findByPlanIdAndDeletedFalse(latestPlan.get().getId());
		if (sessions.isEmpty()) {
			return TrainingEnergySummary.ZERO;
		}
		List<Training> scheduledSessions = sessions.stream().filter(s -> !s.isTemplate()).toList();
		List<Training> effectiveSessions = scheduledSessions.isEmpty() ? sessions : scheduledSessions;

		// Seleciona uma semana representativa (menor weekNumber) para não duplicar blocos em planos multi-semana.
		List<Training> representativeWeek = selectRepresentativeWeek(effectiveSessions);

		int distinctDays = (int) representativeWeek.stream()
				.map(Training::getDayOfWeek)
				.distinct()
				.count();
		int daysPerWeek = Math.max(1, Math.min(7, distinctDays));

		List<ActivityEnergyExpenditure> activities = new ArrayList<>();
		activities.add(new ActivityEnergyExpenditure(
				ActivityEnergyExpenditure.Modality.STRENGTH,
				ActivityEnergyExpenditure.Modality.STRENGTH.defaultMet(),
				DEFAULT_STRENGTH_DURATION_MINUTES,
				daysPerWeek));

		// T-120 (#262): blocos de CARDIO e STRETCHING por dia alimentam automaticamente o cálculo semanal de METs.
		for (Training session : representativeWeek) {
			for (ActivityBlock block : session.getActivityBlocks()) {
				activities.add(new ActivityEnergyExpenditure(
						block.getType().toModality(),
						block.getMet(),
						block.durationMinutesRounded(),
						1));
			}
		}

		ActivityEnergyExpenditure.WeeklySummary summary = ActivityEnergyExpenditure.calculateWeekly(
				activities, weightKg);
		return new TrainingEnergySummary(
				summary.weeklyGrossKcal(),
				summary.dailyAverageGrossKcal(),
				summary.weeklyNetKcal(),
				summary.dailyAverageNetKcal());
	}

	private static List<Training> selectRepresentativeWeek(List<Training> sessions) {
		int minWeek = sessions.stream().mapToInt(Training::getWeekNumber).min().orElse(0);
		return sessions.stream().filter(s -> s.getWeekNumber() == minWeek).toList();
	}

	/**
	 * Resumo público do gasto energético de treino exposto a outros módulos.
	 *
	 * @param weeklyGrossKcal       gasto semanal bruto (MET × peso × horas × dias)
	 * @param dailyAverageGrossKcal média diária bruta (kcal/dia)
	 * @param weeklyNetKcal         gasto semanal líquido ((MET − 1) × peso × horas × dias)
	 * @param dailyAverageNetKcal   média diária líquida (kcal/dia), usada no Modelo Completo do GET
	 */
	public record TrainingEnergySummary(
			BigDecimal weeklyGrossKcal,
			BigDecimal dailyAverageGrossKcal,
			BigDecimal weeklyNetKcal,
			BigDecimal dailyAverageNetKcal) {

		public static final TrainingEnergySummary ZERO = new TrainingEnergySummary(
				BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
				BigDecimal.ZERO,
				BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
				BigDecimal.ZERO);
	}
}
