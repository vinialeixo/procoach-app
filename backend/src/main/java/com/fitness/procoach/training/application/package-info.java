/**
 * API pública do módulo training (T-117): expõe {@code TrainingEnergyQuery}
 * para que outros módulos (ex.: nutrition) consultem o gasto energético estimado
 * de treino sem acoplar ao domínio interno de training.
 */
@org.springframework.modulith.NamedInterface("api")
package com.fitness.procoach.training.application;
