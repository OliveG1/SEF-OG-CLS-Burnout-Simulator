package com.example.clsreplayburnoutsim;

// hello to whomever is reading my code... I have a rlly specific style so here's how you can follow along! Read the following:
/**
 * Brackets ALWAYS have their own line
 * Error free code (IE - Semicolons, finish bracket sequences, close parenthesis)
 * Clarifying parenthesis are needed only if you need to use them
 * Lower camel-case for variables, Upper camel-case for classes for code files - I don't fully uppercase my constants
 * Break lines over 100 characters logically (promotes readable code)
 * Function names are be moral, and specific to what they do.
 * I use curly brackets for ALL control structures (if, for, while, etc.)
 * Use tabs and whitespace properly, to promote readability of code. ALL bodies of control statements are be properly indented.
 * Control statements must not be on the same line as any sort of function or statement.
 * Provide comprehensive Javadoc comments for public classes, methods, and fields to explain their purpose, parameters, return values, and any exceptions.
 * I don't have any errors... I have 8 warnings but that's besides the point.
 * All functions should be placed on the bottom of the code, outside of any classes it is not applicable to being inside of.
 * For loops are the ONLY place where variables can be defined without good naming conventions or specifications.
 */

// Okay, that's the end of it. Good luck!
public class ClsReplayBurnoutConsoleApp
{
    private static final int networkUnitCount = 64;
    private static final int totalPatternCount = 60;
    private static final int encodingTicksPerPattern = 3;
    private static final int totalSeedCount = 30;
    private static final double fastLearningRate = 0.085;
    private static final double slowLearningRate = 0.018;
    private static final double fastWeightLimit = 1.0;
    private static final double slowWeightLimit = 1.5;
    private static final double vesicleDepletionStep = 0.14;
    private static final double vesicleRecoveryRate = 0.11;
    private static final double energyDrainStep = 0.042;
    private static final double energyRecoveryStep = 0.065;
    private static final double saturationTriggerThreshold = 0.52;
    private static final double energyTriggerThreshold = 0.48;
    private static final int adaptiveReplayTickCount = 4;
    private static final int fixedReplayInterval = 5;
    private static final int fixedReplayTickCount = 3;
    private static final int cramTriggerPatternIndex = 44;
    private static final int cramReplayTickCount = 36;
    private static final double distractionNoiseStrength = 0.28;
    private static final double recallCorruptionRate = 0.25;
    private static final String outputCsvFileName = "cls_burnout_results.csv";
    private static final String[] schedulePolicies =
            {
                    "NONE",
                    "FIXED",
                    "CRAM",
                    "ADAPTIVE",
                    "DISTRACTED"
            };

public static void main(String[] commandLineArgs)
    {
        java.util.List<String> csvRows = new java.util.ArrayList<String>();
        java.util.List<double[]> summaryAccumulator = new java.util.ArrayList<double[]>();

        for (int p = 0; p < schedulePolicies.length; p++)
        {
            String currentPolicy = schedulePolicies[p];
            double earlySum = 0.0;
            double lateSum = 0.0;
            double overallSum = 0.0;
            double energySum = 0.0;
            double vesicleSum = 0.0;
            double ticksSum = 0.0;
            int validSeedCount = 0;

            for (int s = 1; s <= totalSeedCount; s++)
            {
                double[] trialMetrics = executeSingleTrial(currentPolicy, s);
                if (trialMetrics != null && trialMetrics.length == 7)
                {
                    earlySum += trialMetrics[0];
                    lateSum += trialMetrics[2];
                    overallSum += trialMetrics[3];
                    energySum += trialMetrics[4];
                    vesicleSum += trialMetrics[5];
                    ticksSum += trialMetrics[6];
                    validSeedCount++;

                    String formattedRow = String.format(
                            java.util.Locale.US,
                            "%s,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%d",
                            currentPolicy,
                            s,
                            trialMetrics[0],
                            trialMetrics[1],
                            trialMetrics[2],
                            trialMetrics[3],
                            trialMetrics[4],
                            trialMetrics[5],
                            (int) trialMetrics[6]
                    );
                    csvRows.add(formattedRow);
                }
            }

            if (validSeedCount > 0)
            {
                summaryAccumulator.add(
                        new double[]
                                {
                                        earlySum / validSeedCount,
                                        lateSum / validSeedCount,
                                        overallSum / validSeedCount,
                                        energySum / validSeedCount,
                                        vesicleSum / validSeedCount,
                                        ticksSum / validSeedCount
                                }
                );
            }
        }

        if (csvRows.isEmpty() || summaryAccumulator.size() != schedulePolicies.length)
        {
            System.err.println("Console simulation did not produce complete trial results.");
            return;
        }

        printConsoleSummary(summaryAccumulator);
        boolean csvWritten = writeResultsCsv(csvRows, outputCsvFileName);
        if (csvWritten)
        {
            System.out.println("Saved simulation output to " + outputCsvFileName);
        }
        else
        {
            System.err.println("Failed to write CSV output file " + outputCsvFileName);
        }
    }

    private static double[] executeSingleTrial(String policyName, int seedNumber)
    {
        if (policyName == null || seedNumber <= 0)
        {
            System.err.println("Invalid trial arguments provided.");
            return null;
        }

        java.util.Random patternStreamRandom = new java.util.Random(seedNumber * 1009L + 17L);
        java.util.Random networkRandom = new java.util.Random(seedNumber * 7919L + 31L);
        java.util.Random evaluationRandom = new java.util.Random(seedNumber * 4241L + 99L);

        double[][] generatedPatterns = new double[totalPatternCount][networkUnitCount];
        for (int i = 0; i < totalPatternCount; i++)
        {
            generatedPatterns[i] = generateBipolarPattern(patternStreamRandom);
        }

        double[][] fastBufferWeights = new double[networkUnitCount][networkUnitCount];
        double[][] slowStoreWeights = new double[networkUnitCount][networkUnitCount];
        double[][] synapticVesiclePools = createInitializedVesiclePools();
        double[] inhibitoryEnergyContainer = new double[] { 1.0 };
        java.util.List<double[]> recentPatternHistory = new java.util.ArrayList<double[]>();
        int replayTicksCounter = 0;

        for (int i = 0; i < totalPatternCount; i++)
        {
            double[] activePattern = generatedPatterns[i];
            recentPatternHistory.add(activePattern);

            for (int t = 0; t < encodingTicksPerPattern; t++)
            {
                encodePatternTick(
                        fastBufferWeights,
                        synapticVesiclePools,
                        inhibitoryEnergyContainer,
                        activePattern,
                        1.0
                );
            }

            int scheduledReplayTicks = determineScheduledReplayTicks(
                    policyName,
                    i,
                    fastBufferWeights,
                    inhibitoryEnergyContainer[0]
            );
            boolean useDistractedReplay = "DISTRACTED".equals(policyName);

            for (int r = 0; r < scheduledReplayTicks; r++)
            {
                executeReplayTick(
                        fastBufferWeights,
                        slowStoreWeights,
                        synapticVesiclePools,
                        inhibitoryEnergyContainer,
                        recentPatternHistory,
                        networkRandom,
                        useDistractedReplay
                );
                replayTicksCounter++;
            }
        }

        double[] recallScores = new double[totalPatternCount];
        for (int i = 0; i < totalPatternCount; i++)
        {
            recallScores[i] = evaluatePatternRecall(
                    fastBufferWeights,
                    slowStoreWeights,
                    synapticVesiclePools,
                    inhibitoryEnergyContainer[0],
                    generatedPatterns[i],
                    evaluationRandom
            );
        }

        double earlyAverage = computeRangeMean(recallScores, 0, 15) * 100.0;
        double middleAverage = computeRangeMean(recallScores, 15, 45) * 100.0;
        double lateAverage = computeRangeMean(recallScores, 45, 60) * 100.0;
        double overallAverage = computeRangeMean(recallScores, 0, 60) * 100.0;
        double finalEnergyPercent = inhibitoryEnergyContainer[0] * 100.0;
        double meanVesiclePercent = computeMeanVesiclePool(synapticVesiclePools) * 100.0;

        return new double[]
                {
                        earlyAverage,
                        middleAverage,
                        lateAverage,
                        overallAverage,
                        finalEnergyPercent,
                        meanVesiclePercent,
                        (double) replayTicksCounter
                };
    }

    private static double[][] createInitializedVesiclePools()
    {
        double[][] pools = new double[networkUnitCount][networkUnitCount];
        for (int i = 0; i < networkUnitCount; i++)
        {
            for (int j = 0; j < networkUnitCount; j++)
            {
                if (i != j)
                {
                    pools[i][j] = 1.0;
                }
            }
        }
        return pools;
    }

    private static int determineScheduledReplayTicks(
            String policyName,
            int completedPatternIndex,
            double[][] fastBufferWeights,
            double currentEnergy
    )
    {
        if ("FIXED".equals(policyName))
        {
            if ((completedPatternIndex + 1) % fixedReplayInterval == 0)
            {
                return fixedReplayTickCount;
            }
            return 0;
        }

        if ("CRAM".equals(policyName))
        {
            if (completedPatternIndex == cramTriggerPatternIndex)
            {
                return cramReplayTickCount;
            }
            return 0;
        }

        if ("ADAPTIVE".equals(policyName) || "DISTRACTED".equals(policyName))
        {
            double fastSaturation = computeFastBufferSaturation(fastBufferWeights);
            boolean bufferCrowded = fastSaturation >= saturationTriggerThreshold;
            boolean energyLow = currentEnergy <= energyTriggerThreshold;
            if (bufferCrowded || energyLow)
            {
                return adaptiveReplayTickCount;
            }
            return 0;
        }

        return 0;
    }

    private static void encodePatternTick(
            double[][] fastBufferWeights,
            double[][] synapticVesiclePools,
            double[] inhibitoryEnergyContainer,
            double[] patternVector,
            double inputStrength
    )
    {
        double currentEnergy = inhibitoryEnergyContainer[0];
        double effectiveGain = inputStrength * (0.45 + 0.55 * currentEnergy);

        for (int i = 0; i < networkUnitCount; i++)
        {
            for (int j = 0; j < networkUnitCount; j++)
            {
                if (i != j)
                {
                    double hebbianProduct = patternVector[i] * patternVector[j];
                    double weightDelta =
                            fastLearningRate * effectiveGain * synapticVesiclePools[i][j] * hebbianProduct;
                    double updatedFastWeight = fastBufferWeights[i][j] + weightDelta;
                    fastBufferWeights[i][j] =
                            clampValue(updatedFastWeight, -fastWeightLimit, fastWeightLimit);

                    double depletedPool =
                            synapticVesiclePools[i][j] - (vesicleDepletionStep * inputStrength);
                    synapticVesiclePools[i][j] = clampValue(depletedPool, 0.05, 1.0);
                }
            }
        }

        double drainedEnergy = currentEnergy - (energyDrainStep * inputStrength);
        inhibitoryEnergyContainer[0] = clampValue(drainedEnergy, 0.05, 1.0);
    }

    private static void executeReplayTick(
            double[][] fastBufferWeights,
            double[][] slowStoreWeights,
            double[][] synapticVesiclePools,
            double[] inhibitoryEnergyContainer,
            java.util.List<double[]> recentPatternHistory,
            java.util.Random networkRandom,
            boolean distractedMode
    )
    {
        if (distractedMode)
        {
            double[] distractionPattern = generateBipolarPattern(networkRandom);
            encodePatternTick(
                    fastBufferWeights,
                    synapticVesiclePools,
                    inhibitoryEnergyContainer,
                    distractionPattern,
                    distractionNoiseStrength
            );
            double partialEnergy =
                    inhibitoryEnergyContainer[0] + (energyRecoveryStep * 0.25);
            inhibitoryEnergyContainer[0] = clampValue(partialEnergy, 0.05, 1.0);
            return;
        }

        int historySize = recentPatternHistory.size();
        if (historySize > 0)
        {
            int replayBurstCount = Math.min(3, historySize);
            int selectionWindow = Math.min(12, historySize);

            for (int b = 0; b < replayBurstCount; b++)
            {
                int offsetFromEnd = networkRandom.nextInt(selectionWindow);
                int chosenIndex = Math.max(0, historySize - 1 - offsetFromEnd);
                double[] storedPattern = recentPatternHistory.get(chosenIndex);
                double[] cuedPattern = corruptPattern(storedPattern, 0.15, networkRandom);
                double[] reactivatedState = settleFastBuffer(
                        fastBufferWeights,
                        synapticVesiclePools,
                        inhibitoryEnergyContainer[0],
                        networkRandom,
                        cuedPattern,
                        3
                );

                for (int i = 0; i < networkUnitCount; i++)
                {
                    for (int j = 0; j < networkUnitCount; j++)
                    {
                        if (i != j)
                        {
                            double slowDelta =
                                    slowLearningRate * reactivatedState[i] * reactivatedState[j];
                            double updatedSlowWeight = slowStoreWeights[i][j] + slowDelta;
                            slowStoreWeights[i][j] =
                                    clampValue(updatedSlowWeight, -slowWeightLimit, slowWeightLimit);
                        }
                    }
                }
            }

            for (int i = 0; i < networkUnitCount; i++)
            {
                for (int j = 0; j < networkUnitCount; j++)
                {
                    if (i != j)
                    {
                        fastBufferWeights[i][j] *= 0.96;
                    }
                }
            }
        }

        for (int i = 0; i < networkUnitCount; i++)
        {
            for (int j = 0; j < networkUnitCount; j++)
            {
                if (i != j)
                {
                    double currentPool = synapticVesiclePools[i][j];
                    double recoveredPool = currentPool + vesicleRecoveryRate * (1.0 - currentPool);
                    synapticVesiclePools[i][j] = clampValue(recoveredPool, 0.05, 1.0);
                }
            }
        }

        double recoveredEnergy = inhibitoryEnergyContainer[0] + energyRecoveryStep;
        inhibitoryEnergyContainer[0] = clampValue(recoveredEnergy, 0.05, 1.0);
    }

    private static double[] settleFastBuffer(
            double[][] fastBufferWeights,
            double[][] synapticVesiclePools,
            double currentEnergy,
            java.util.Random networkRandom,
            double[] initialCue,
            int settlingSteps
    )
    {
        double[] currentState = java.util.Arrays.copyOf(initialCue, initialCue.length);
        double backgroundNoiseScale = (1.0 - currentEnergy) * 0.45;

        for (int s = 0; s < settlingSteps; s++)
        {
            double[] nextState = new double[networkUnitCount];
            for (int i = 0; i < networkUnitCount; i++)
            {
                double synapticSum = 0.0;
                for (int j = 0; j < networkUnitCount; j++)
                {
                    if (i != j)
                    {
                        double effectiveWeight =
                                fastBufferWeights[i][j] * synapticVesiclePools[i][j];
                        synapticSum += effectiveWeight * currentState[j];
                    }
                }
                double noisyActivation =
                        synapticSum + (networkRandom.nextGaussian() * backgroundNoiseScale);
                nextState[i] = (noisyActivation >= 0.0) ? 1.0 : -1.0;
            }
            currentState = nextState;
        }
        return currentState;
    }

    private static double evaluatePatternRecall(
            double[][] fastBufferWeights,
            double[][] slowStoreWeights,
            double[][] synapticVesiclePools,
            double currentEnergy,
            double[] originalPattern,
            java.util.Random evaluationRandom
    )
    {
        double[] probeState =
                corruptPattern(originalPattern, recallCorruptionRate, evaluationRandom);
        double recallNoiseScale = (1.0 - currentEnergy) * 0.35;

        for (int step = 0; step < 4; step++)
        {
            double[] updatedState = new double[networkUnitCount];
            for (int i = 0; i < networkUnitCount; i++)
            {
                double combinedInput = 0.0;
                for (int j = 0; j < networkUnitCount; j++)
                {
                    if (i != j)
                    {
                        double fastContribution =
                                0.35 * fastBufferWeights[i][j] * synapticVesiclePools[i][j];
                        double totalWeight = slowStoreWeights[i][j] + fastContribution;
                        combinedInput += totalWeight * probeState[j];
                    }
                }
                double totalDrive =
                        combinedInput + (evaluationRandom.nextGaussian() * recallNoiseScale);
                updatedState[i] = (totalDrive >= 0.0) ? 1.0 : -1.0;
            }
            probeState = updatedState;
        }

        int matchingUnits = 0;
        for (int i = 0; i < networkUnitCount; i++)
        {
            if (probeState[i] == originalPattern[i])
            {
                matchingUnits++;
            }
        }
        return (double) matchingUnits / (double) networkUnitCount;
    }

    private static double[] generateBipolarPattern(java.util.Random randomSource)
    {
        double[] bipolarVector = new double[networkUnitCount];
        for (int i = 0; i < networkUnitCount; i++)
        {
            bipolarVector[i] = randomSource.nextBoolean() ? 1.0 : -1.0;
        }
        return bipolarVector;
    }

    private static double[] corruptPattern(
            double[] sourcePattern,
            double flipProbability,
            java.util.Random randomSource
    )
    {
        double[] corruptedVector = new double[sourcePattern.length];
        for (int i = 0; i < sourcePattern.length; i++)
        {
            if (randomSource.nextDouble() < flipProbability)
            {
                corruptedVector[i] = -sourcePattern[i];
            }
            else
            {
                corruptedVector[i] = sourcePattern[i];
            }
        }
        return corruptedVector;
    }

    private static double computeFastBufferSaturation(double[][] fastBufferWeights)
    {
        double sumRatio = 0.0;
        int pairCount = 0;
        for (int i = 0; i < networkUnitCount; i++)
        {
            for (int j = i + 1; j < networkUnitCount; j++)
            {
                sumRatio += Math.abs(fastBufferWeights[i][j]) / fastWeightLimit;
                pairCount++;
            }
        }
        return (pairCount > 0) ? (sumRatio / pairCount) : 0.0;
    }

    private static double computeMeanVesiclePool(double[][] synapticVesiclePools)
    {
        double sumVesicles = 0.0;
        int pairCount = 0;
        for (int i = 0; i < networkUnitCount; i++)
        {
            for (int j = i + 1; j < networkUnitCount; j++)
            {
                sumVesicles += synapticVesiclePools[i][j];
                pairCount++;
            }
        }
        return (pairCount > 0) ? (sumVesicles / pairCount) : 0.0;
    }

    private static double computeRangeMean(double[] values, int startInclusive, int endExclusive)
    {
        if (values == null || startInclusive < 0 || endExclusive > values.length)
        {
            return 0.0;
        }
        if (endExclusive <= startInclusive)
        {
            return 0.0;
        }
        double sum = 0.0;
        for (int i = startInclusive; i < endExclusive; i++)
        {
            sum += values[i];
        }
        return sum / (endExclusive - startInclusive);
    }

    private static double clampValue(double targetValue, double minimumValue, double maximumValue)
    {
        if (targetValue < minimumValue)
        {
            return minimumValue;
        }
        if (targetValue > maximumValue)
        {
            return maximumValue;
        }
        return targetValue;
    }

    private static void printConsoleSummary(java.util.List<double[]> summaryAccumulator)
    {
        System.out.println("CLS Replay Burnout Console Simulation Summary (30 Seeds)");
        System.out.println(
                "Policy | Early(0-14) | Late(45-59) | Overall | FinalEnergy | MeanVesicles | ReplayTicks"
        );

        for (int p = 0; p < schedulePolicies.length; p++)
        {
            double[] stats = summaryAccumulator.get(p);
            System.out.printf(
                    java.util.Locale.US,
                    "%s | %.2f%% | %.2f%% | %.2f%% | %.2f%% | %.2f%% | %.1f%n",
                    schedulePolicies[p],
                    stats[0],
                    stats[1],
                    stats[2],
                    stats[3],
                    stats[4],
                    stats[5]
            );
        }
    }

    private static boolean writeResultsCsv(java.util.List<String> csvRows, String filePath)
    {
        if (csvRows == null || filePath == null || filePath.trim().isEmpty())
        {
            System.err.println("Invalid CSV file parameters.");
            return false;
        }

        java.io.PrintWriter csvWriter = null;
        try
        {
            csvWriter = new java.io.PrintWriter(new java.io.FileWriter(filePath));
            csvWriter.println(
                    "policy,seed,early_recall,mid_recall,late_recall,overall_recall,final_energy,mean_vesicles,replay_ticks"
            );

            for (int i = 0; i < csvRows.size(); i++)
            {
                csvWriter.println(csvRows.get(i));
            }

            csvWriter.flush();
            return true;
        }
        catch (java.io.IOException ioException)
        {
            System.err.println("Error writing CSV output: " + ioException.getMessage());
            return false;
        }
        finally
        {
            if (csvWriter != null)
            {
                csvWriter.close();
            }
        }
    }
}