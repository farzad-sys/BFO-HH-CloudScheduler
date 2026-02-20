package bfohh.main;

import bfohh.algorithm.BFO_HH;
import bfohh.algorithm.FitnessFunction;
import bfohh.cloud.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import java.util.*;

public class Main {
    public static void main(String[] args) {
        System.out.println("=====================================");
        System.out.println("شروع اجرای BFO-HH Scheduler");
        System.out.println("=====================================");
        
        try {
            CloudSim.init(1, Calendar.getInstance(), false);
            
            System.out.println("ایجاد دیتاسنتر با 150 هاست...");
            Datacenter datacenter = DatacenterBuilder.createDatacenter("Datacenter_1", 150);
            
            DatacenterBroker broker = new DatacenterBroker("Broker");
            int brokerId = broker.getId();
            
            System.out.println("ایجاد 100 ماشین مجازی...");
            List<Vm> vms = VmBuilder.createVms(brokerId, 100);
            
            int taskCount = 50;
            System.out.println("ایجاد " + taskCount + " تسک با اولویت‌های مختلف...");
            
            // ایجاد لیست PriorityAwareCloudlet
            List<PriorityAwareCloudlet> priorityCloudlets = new ArrayList<>();
            for (int i = 0; i < taskCount; i++) {
                int priority = 1 + (int)(Math.random() * 3);
                long length = 4000 + (int)(Math.random() * 2000);
                double deadline = 100 + Math.random() * 200;
                
                PriorityAwareCloudlet pCloudlet = new PriorityAwareCloudlet(
                    i, length, 1, 300, 300,
                    new UtilizationModelFull(),
                    new UtilizationModelFull(),
                    new UtilizationModelFull(),
                    priority, deadline
                );
                pCloudlet.setUserId(brokerId);
                priorityCloudlets.add(pCloudlet);
            }
            
            // برای Broker به List<Cloudlet> نیاز داریم
            List<Cloudlet> cloudletsForBroker = new ArrayList<>(priorityCloudlets);
            
            broker.submitVmList(vms);
            broker.submitCloudletList(cloudletsForBroker);
            
            System.out.println("در حال اجرای الگوریتم BFO-HH...");
            
            FitnessFunction fitnessFunction = new FitnessFunction();
            BFO_HH bfo = new BFO_HH(10, fitnessFunction);
            
            // اینجا فقط ۳ آرگومان پاس می‌دیم
            BFO_HH.Bacterium best = bfo.optimize(priorityCloudlets, vms, 100);
            
            if (best != null) System.out.println("بهترین fitness پیدا شده: " + best.fitness);
            
            System.out.println("شروع شبیه‌سازی CloudSim...");
            CloudSim.startSimulation();
            
            List<Cloudlet> resultList = broker.getCloudletReceivedList();
            CloudSim.stopSimulation();
            
            printResults(resultList);
            
            System.out.println("=====================================");
            System.out.println("شبیه‌سازی با موفقیت به پایان رسید!");
            System.out.println("=====================================");
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    private static void printResults(List<Cloudlet> list) {
        System.out.println("\n========== نتایج نهایی ==========");
        System.out.println("Cloudlet ID\tStatus\tVM ID\tTime\tStart Time\tFinish Time");
        
        int successCount = 0;
        double totalTime = 0;
        
        for (Cloudlet cloudlet : list) {
            System.out.print(cloudlet.getCloudletId() + "\t\t");
            if (cloudlet.getStatus() == Cloudlet.SUCCESS) {
                System.out.print("SUCCESS\t\t");
                System.out.print(cloudlet.getVmId() + "\t\t");
                System.out.printf("%.2f\t\t", cloudlet.getActualCPUTime());
                System.out.printf("%.2f\t\t", cloudlet.getExecStartTime());
                System.out.printf("%.2f\n", cloudlet.getFinishTime());
                successCount++;
                totalTime += cloudlet.getActualCPUTime();
            } else {
                System.out.println("FAILED");
            }
        }
        
        System.out.println("\n========== خلاصه ==========");
        System.out.println("تعداد کل تسک‌ها: " + list.size());
        System.out.println("تسک‌های موفق: " + successCount);
        System.out.printf("میانگین زمان اجرا: %.2f\n", totalTime / successCount);
    }
}