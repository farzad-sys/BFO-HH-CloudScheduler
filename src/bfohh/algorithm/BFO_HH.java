package bfohh.algorithm;

import bfohh.cloud.PriorityAwareCloudlet;
import bfohh.comparison.SchedulingAlgorithm;
import org.cloudbus.cloudsim.Vm;

import java.util.*;

public class BFO_HH implements SchedulingAlgorithm {
    
    private int S = 50;
    private int Nc = 100;
    private int Ns = 4;
    private int Nre = 4;
    private int Ned = 2;
    private double Ped = 0.25;
    private double C = 0.1;
    private int dimension;
    private List<Bacterium> population;
    private FitnessFunction fitnessFunction;
    private HeuristicOperator heuristicOperator;
    private Random random;
    
    public enum Heuristic { SELECT, MOVE, SWAP, DROP }
    
    public class Bacterium {
        public double[] position;
        public List<Heuristic> heuristicSequence;
        public double fitness;
        public double health;
        public Schedule bestSchedule;
        
        public Bacterium(int dim) {
            this.position = new double[dim];
            this.heuristicSequence = new ArrayList<>();
            this.fitness = Double.MAX_VALUE;
            this.health = 0.0;
            this.bestSchedule = null;
            for (int i = 0; i < dim; i++) position[i] = random.nextDouble();
            for (int i = 0; i < 10; i++) heuristicSequence.add(getRandomHeuristic());
        }
        
        public void tumble() {
            double[] delta = new double[dimension];
            double norm = 0.0;
            for (int i = 0; i < dimension; i++) {
                delta[i] = random.nextDouble() * 2 - 1;
                norm += delta[i] * delta[i];
            }
            norm = Math.sqrt(norm);
            for (int i = 0; i < dimension; i++) position[i] += C * (delta[i] / norm);
        }
        
        public Bacterium copy() {
            Bacterium copy = new Bacterium(dimension);
            System.arraycopy(this.position, 0, copy.position, 0, dimension);
            copy.heuristicSequence = new ArrayList<>(this.heuristicSequence);
            copy.fitness = this.fitness;
            copy.health = this.health;
            if (this.bestSchedule != null) copy.bestSchedule = this.bestSchedule.copy();
            return copy;
        }
    }
    
    public static class Schedule {
        private Map<Integer, Integer> assignments = new HashMap<>();
        private double fitness = Double.MAX_VALUE;
        
        public void assign(int cloudletId, int vmId) { assignments.put(cloudletId, vmId); }
        public int getVmForCloudlet(int cloudletId) { return assignments.getOrDefault(cloudletId, -1); }
        public Map<Integer, Integer> getAllAssignments() { return assignments; }
        public double getFitness() { return fitness; }
        public void setFitness(double fitness) { this.fitness = fitness; }
        
        public Schedule copy() {
            Schedule copy = new Schedule();
            copy.assignments = new HashMap<>(this.assignments);
            copy.fitness = this.fitness;
            return copy;
        }
    }
    
    public BFO_HH(int dimension, FitnessFunction fitnessFunction) {
        this.dimension = dimension;
        this.fitnessFunction = fitnessFunction;
        this.heuristicOperator = new HeuristicOperator();
        this.random = new Random();
        this.population = new ArrayList<>();
    }
    
    private Heuristic getRandomHeuristic() {
        Heuristic[] heuristics = Heuristic.values();
        return heuristics[random.nextInt(heuristics.length)];
    }
    
    @Override
    public BFO_HH.Schedule schedule(List<PriorityAwareCloudlet> cloudlets, List<Vm> vms) {
        Bacterium best = optimize(cloudlets, vms, 100);
        if (best != null && best.bestSchedule != null) {
            return best.bestSchedule;
        }
        // اگه بهترین جواب پیدا نشد، Schedule خالی برگردون
        return new Schedule();
    }
    
    public Bacterium optimize(List<PriorityAwareCloudlet> cloudlets, List<Vm> vms, int maxIterations) {
        for (int i = 0; i < S; i++) population.add(new Bacterium(dimension));
        
        Bacterium globalBest = null;
        double globalBestFitness = Double.MAX_VALUE;
        
        for (int l = 0; l < Ned; l++) {
            for (int k = 0; k < Nre; k++) {
                for (int j = 0; j < Nc; j++) {
                    for (int i = 0; i < S; i++) {
                        Bacterium bacterium = population.get(i);
                        convertPositionToHeuristics(bacterium);
                        
                        Schedule schedule = applyHeuristics(bacterium.heuristicSequence, cloudlets, vms, bacterium.bestSchedule);
                        double newFitness = calculateScheduleFitness(schedule, cloudlets, vms);
                        
                        if (newFitness < bacterium.fitness) {
                            bacterium.fitness = newFitness;
                            bacterium.bestSchedule = schedule;
                        }
                        
                        double lastFitness = bacterium.fitness;
                        bacterium.tumble();
                        
                        convertPositionToHeuristics(bacterium);
                        schedule = applyHeuristics(bacterium.heuristicSequence, cloudlets, vms, bacterium.bestSchedule);
                        newFitness = calculateScheduleFitness(schedule, cloudlets, vms);
                        
                        int m = 0;
                        while (m < Ns && newFitness < lastFitness) {
                            lastFitness = newFitness;
                            if (newFitness < bacterium.fitness) {
                                bacterium.fitness = newFitness;
                                bacterium.bestSchedule = schedule;
                            }
                            bacterium.tumble();
                            convertPositionToHeuristics(bacterium);
                            schedule = applyHeuristics(bacterium.heuristicSequence, cloudlets, vms, bacterium.bestSchedule);
                            newFitness = calculateScheduleFitness(schedule, cloudlets, vms);
                            m++;
                        }
                        
                        bacterium.health += bacterium.fitness;
                        if (bacterium.fitness < globalBestFitness) {
                            globalBestFitness = bacterium.fitness;
                            globalBest = bacterium;
                        }
                    }
                }
                
                population.sort((b1, b2) -> Double.compare(b1.health, b2.health));
                int sr = S / 2;
                for (int i = 0; i < sr; i++) population.remove(population.size() - 1);
                List<Bacterium> strongOnes = new ArrayList<>(population.subList(0, sr));
                for (Bacterium strong : strongOnes) population.add(strong.copy());
            }
            
            for (int i = 0; i < S; i++) {
                if (random.nextDouble() < Ped) {
                    Bacterium b = population.get(i);
                    for (int d = 0; d < dimension; d++) b.position[d] = random.nextDouble();
                    b.heuristicSequence.clear();
                    for (int s = 0; s < 10; s++) b.heuristicSequence.add(getRandomHeuristic());
                }
            }
        }
        return globalBest;
    }
    
    private void convertPositionToHeuristics(Bacterium bacterium) {
        bacterium.heuristicSequence.clear();
        for (double value : bacterium.position) {
            if (value < 0.25) bacterium.heuristicSequence.add(Heuristic.SELECT);
            else if (value < 0.5) bacterium.heuristicSequence.add(Heuristic.MOVE);
            else if (value < 0.75) bacterium.heuristicSequence.add(Heuristic.SWAP);
            else bacterium.heuristicSequence.add(Heuristic.DROP);
        }
    }
    
    private Schedule applyHeuristics(List<Heuristic> heuristics, List<PriorityAwareCloudlet> cloudlets, List<Vm> vms, Schedule currentSchedule) {
        Schedule newSchedule = (currentSchedule == null || currentSchedule.getAllAssignments().isEmpty()) 
            ? createInitialSchedule(cloudlets, vms) : currentSchedule.copy();
        
        Map<Integer, Integer> assignments = new HashMap<>(newSchedule.getAllAssignments());
        
        for (Heuristic h : heuristics) {
            switch (h) {
                case SELECT: assignments = applySelectHeuristic(assignments, cloudlets, vms); break;
                case MOVE: assignments = heuristicOperator.move(assignments, cloudlets, vms); break;
                case SWAP: assignments = heuristicOperator.swap(assignments, cloudlets, vms); break;
                case DROP: assignments = heuristicOperator.drop(assignments, cloudlets, vms); break;
            }
        }
        
        for (PriorityAwareCloudlet cloudlet : cloudlets) {
            if (!assignments.containsKey(cloudlet.getCloudletId())) {
                assignments.put(cloudlet.getCloudletId(), heuristicOperator.select(cloudlet, vms));
            }
        }
        
        for (Map.Entry<Integer, Integer> entry : assignments.entrySet()) {
            newSchedule.assign(entry.getKey(), entry.getValue());
        }
        return newSchedule;
    }
    
    private Schedule createInitialSchedule(List<PriorityAwareCloudlet> cloudlets, List<Vm> vms) {
        Schedule schedule = new Schedule();
        for (PriorityAwareCloudlet cloudlet : cloudlets) {
            schedule.assign(cloudlet.getCloudletId(), heuristicOperator.select(cloudlet, vms));
        }
        return schedule;
    }
    
    private Map<Integer, Integer> applySelectHeuristic(Map<Integer, Integer> assignments, List<PriorityAwareCloudlet> cloudlets, List<Vm> vms) {
        Map<Integer, Integer> newAssignments = new HashMap<>(assignments);
        for (PriorityAwareCloudlet cloudlet : cloudlets) {
            if (!newAssignments.containsKey(cloudlet.getCloudletId())) {
                newAssignments.put(cloudlet.getCloudletId(), heuristicOperator.select(cloudlet, vms));
            }
        }
        return newAssignments;
    }
    
    private double calculateScheduleFitness(Schedule schedule, List<PriorityAwareCloudlet> cloudlets, List<Vm> vms) {
        double totalCost = 0, maxFinishTime = 0, totalPenalty = 0;
        
        for (Map.Entry<Integer, Integer> entry : schedule.getAllAssignments().entrySet()) {
            PriorityAwareCloudlet cloudlet = findCloudletById(cloudlets, entry.getKey());
            Vm vm = findVmById(vms, entry.getValue());
            
            if (cloudlet != null && vm != null) {
                double execTime = (double) cloudlet.getCloudletLength() / vm.getMips();
                totalCost += execTime * (0.05 + vm.getMips() / 20000.0);
                maxFinishTime = Math.max(maxFinishTime, execTime);
                
                if (execTime > cloudlet.getDeadline()) {
                    totalPenalty += (execTime - cloudlet.getDeadline()) * getPriorityWeight(cloudlet.getPriority());
                }
            }
        }
        return totalCost * 0.3 + maxFinishTime * 0.3 + totalPenalty * 0.4;
    }
    
    private double getPriorityWeight(int priority) {
        switch (priority) {
            case 1: return 3.0;
            case 2: return 1.5;
            default: return 1.0;
        }
    }
    
    private PriorityAwareCloudlet findCloudletById(List<PriorityAwareCloudlet> cloudlets, int id) {
        for (PriorityAwareCloudlet c : cloudlets) if (c.getCloudletId() == id) return c;
        return null;
    }
    
    private Vm findVmById(List<Vm> vms, int id) {
        for (Vm v : vms) if (v.getId() == id) return v;
        return null;
    }
    
    @Override
    public String getName() {
        return "BFO-HH";
    }
}