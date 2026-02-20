package bfohh.experiment;

import bfohh.algorithm.BFO_HH;
import bfohh.algorithm.FitnessFunction;
import bfohh.comparison.*;
import bfohh.cloud.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import java.util.*;
import java.io.FileWriter;
import java.io.PrintWriter;

public class ExperimentRunner {
    
    private static final int NUM_RUNS = 1;
    private static final int[] TASK_COUNTS = {20, 50, 100, 150, 200};
    private static final int VM_COUNT = 100;
    private static final int HOST_COUNT = 200;
    
    private SchedulingAlgorithm[] algorithms = {
        new BFO_HH(10, new FitnessFunction()),
        new GA(),
        new PSO(),
        new ACO(),
        new ABC()
    };
    
    private Map<String, List<Double>> fitnessResults = new HashMap<>();
    private Map<String, List<Double>> makespanResults = new HashMap<>();
    private Map<String, List<Double>> energyResults = new HashMap<>();
    
    public void runExperiments() throws Exception {
        System.out.println("============================================================");
        System.out.println("شروع آزمایش‌های مقایسه‌ای با ۵ الگوریتم");
        System.out.println("============================================================");
        
        for (SchedulingAlgorithm algo : algorithms) {
            fitnessResults.put(algo.getName(), new ArrayList<>());
            makespanResults.put(algo.getName(), new ArrayList<>());
            energyResults.put(algo.getName(), new ArrayList<>());
        }
        
        for (int taskCount : TASK_COUNTS) {
            System.out.println("\n============================================================");
            System.out.println("آزمایش با " + taskCount + " تسک");
            System.out.println("============================================================");
            
            for (SchedulingAlgorithm algo : algorithms) {
                fitnessResults.get(algo.getName()).clear();
                makespanResults.get(algo.getName()).clear();
                energyResults.get(algo.getName()).clear();
            }
            
            for (int run = 0; run < NUM_RUNS; run++) {
                System.out.print("اجرای " + (run+1) + " از " + NUM_RUNS + "... ");
                
                // اجرای شبیه‌سازی برای این تکرار
                runSingleSimulation(taskCount);
                
                System.out.println("انجام شد");
            }
            
            printResults(taskCount);
        }
        
        System.out.println("\n============================================================");
        System.out.println("همه آزمایش‌ها با موفقیت انجام شد!");
        System.out.println("============================================================");
    }
    
    private void runSingleSimulation(int taskCount) throws Exception {
        
        // ایجاد محیط شبیه‌سازی
        CloudSim.init(1, Calendar.getInstance(), false);
        Datacenter datacenter = DatacenterBuilder.createDatacenter("DC_" + taskCount, HOST_COUNT);
        DatacenterBroker broker = new DatacenterBroker("Broker");
        int brokerId = broker.getId();
        
        List<Vm> vms = VmBuilder.createVms(brokerId, VM_COUNT);
        List<PriorityAwareCloudlet> cloudlets = CloudletBuilder.createCloudlets(brokerId, taskCount);
        List<Cloudlet> cloudletsForBroker = new ArrayList<>(cloudlets);
        
        broker.submitVmList(vms);
        broker.submitCloudletList(cloudletsForBroker);
        
        // اجرای هر الگوریتم
        for (SchedulingAlgorithm algo : algorithms) {
            
            // دریافت Schedule از الگوریتم
            BFO_HH.Schedule schedule = algo.schedule(cloudlets, vms);
            
            // اعمال Schedule به Cloudlet‌ها
            for (PriorityAwareCloudlet cloudlet : cloudlets) {
                int vmId = schedule.getVmForCloudlet(cloudlet.getCloudletId());
                if (vmId != -1) {
                    cloudlet.setVmId(vmId);
                }
            }
            
            // شروع شبیه‌سازی
            CloudSim.startSimulation();
            
            // دریافت نتایج
            List<Cloudlet> resultList = broker.getCloudletReceivedList();
            CloudSim.stopSimulation();
            
            // محاسبه Metrics
            double makespan = 0;
            double energy = 0;
            for (Cloudlet c : resultList) {
                makespan = Math.max(makespan, c.getFinishTime());
                energy += c.getActualCPUTime() * 250;
            }
            
            // محاسبه Fitness
            double fitness = calculateFitness(schedule, cloudlets, vms);
            
            // ذخیره نتایج
            fitnessResults.get(algo.getName()).add(fitness);
            makespanResults.get(algo.getName()).add(makespan);
            energyResults.get(algo.getName()).add(energy);
            
            // ریست کردن CloudSim برای الگوریتم بعدی
            CloudSim.init(1, Calendar.getInstance(), false);
            broker = new DatacenterBroker("Broker");
            brokerId = broker.getId();
            broker.submitVmList(vms);
            broker.submitCloudletList(cloudletsForBroker);
        }
    }
    
    private double calculateFitness(BFO_HH.Schedule schedule, List<PriorityAwareCloudlet> cloudlets, List<Vm> vms) {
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
    
    private void printResults(int taskCount) throws Exception {
        String filename = "comparison_results_" + taskCount + ".txt";
        PrintWriter writer = new PrintWriter(new FileWriter(filename));
        
        writer.println("نتایج برای " + taskCount + " تسک (تکرار = " + NUM_RUNS + ")\n");
        
        writer.println("Fitness:");
        for (SchedulingAlgorithm algo : algorithms) {
            String name = algo.getName();
            List<Double> values = fitnessResults.get(name);
            double mean = calculateMean(values);
            double std = calculateStdDev(values, mean);
            writer.printf("%s: %.4f ± %.4f\n", name, mean, std);
        }
        
        writer.println("\nMakespan:");
        for (SchedulingAlgorithm algo : algorithms) {
            String name = algo.getName();
            List<Double> values = makespanResults.get(name);
            double mean = calculateMean(values);
            double std = calculateStdDev(values, mean);
            writer.printf("%s: %.4f ± %.4f\n", name, mean, std);
        }
        
        writer.println("\nEnergy:");
        for (SchedulingAlgorithm algo : algorithms) {
            String name = algo.getName();
            List<Double> values = energyResults.get(name);
            double mean = calculateMean(values);
            double std = calculateStdDev(values, mean);
            writer.printf("%s: %.2f ± %.2f\n", name, mean, std);
        }
        
        writer.close();
        System.out.println("نتایج در " + filename + " ذخیره شد");
    }
    
    private double calculateMean(List<Double> values) {
        if (values.isEmpty()) return 0;
        double sum = 0;
        for (double v : values) sum += v;
        return sum / values.size();
    }
    
    private double calculateStdDev(List<Double> values, double mean) {
        if (values.size() < 2) return 0;
        double sum = 0;
        for (double v : values) {
            sum += Math.pow(v - mean, 2);
        }
        return Math.sqrt(sum / (values.size() - 1));
    }
    
    public static void main(String[] args) {
        ExperimentRunner runner = new ExperimentRunner();
        try {
            runner.runExperiments();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}