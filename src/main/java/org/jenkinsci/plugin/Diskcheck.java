package org.jenkinsci.plugin;

import hudson.AbortException;
import hudson.Extension;
import hudson.FilePath;
import hudson.Launcher;
import hudson.model.BuildListener;
import hudson.model.AbstractBuild;
import hudson.model.Descriptor;
import hudson.model.Computer;
import hudson.tasks.BuildWrapper;
import hudson.node_monitors.*;
import hudson.model.Node;
import hudson.model.Result;
import hudson.tasks.BatchFile;
import hudson.tasks.CommandInterpreter;
import hudson.tasks.Shell;
import hudson.util.RemotingDiagnostics;

import org.kohsuke.stapler.DataBoundConstructor;

import java.io.File;
import java.io.IOException;
import java.io.PrintStream;

import hudson.node_monitors.DiskSpaceMonitorDescriptor;

import hudson.model.TaskListener;
import hudson.tasks.BuildStepDescriptor;
import hudson.model.AbstractProject;
import hudson.model.Run;
import org.jenkinsci.Symbol;
import jenkins.model.Jenkins;
import org.jenkinsci.plugins.workflow.steps.Step;
import org.jenkinsci.plugins.workflow.steps.StepExecution;
import org.jenkinsci.plugins.workflow.steps.StepDescriptor;
import org.jenkinsci.plugins.workflow.steps.StepContext;
import org.jenkinsci.plugins.workflow.steps.SynchronousNonBlockingStepExecution;
import java.util.Set;
import com.google.common.collect.ImmutableSet;
import lombok.Getter;
import hudson.EnvVars;


/**
 * Class to allow any build step to be performed before the SCM checkout occurs.
 * 
 * @author Manoj Thakkar
 * 
 */


public class Diskcheck extends Step {


	private final String targetNodeName;

	/**
	 * Constructor taking a list of buildsteps to use.
	 * 
	 * @param buildstep
	 *            list of but steps configured in the UI
	 */
	@DataBoundConstructor
	public Diskcheck(String nodeName) {
		this.targetNodeName = nodeName;
	}
    
    public String getTargetNodeName() {
        return targetNodeName;
    }
    
    @Override
    public StepExecution start(StepContext context) throws Exception {
        return new Execution(this, context);
    }
    
    private static class Execution extends SynchronousNonBlockingStepExecution<Float> {
        @Getter
        private transient final Diskcheck step;
        
        @Getter
        private final transient TaskListener listener;

        Execution(Diskcheck step, StepContext context) throws IOException, InterruptedException {
            super(context);
            this.step = step;
            this.listener = context.get(TaskListener.class);
        }

        @Override
        protected Float run() throws Exception {
            PrintStream log = getListener().getLogger();
            String nodeName = getStep().getTargetNodeName();
            Jenkins jenkinsObject = Jenkins.getInstanceOrNull();
            Float diskFreeSize = null;
            if (jenkinsObject != null) {
                Node nodeObject = null;
                if (nodeName.equalsIgnoreCase("master")) {
                    nodeObject = jenkinsObject;
                } else {
                    nodeObject = jenkinsObject.getNode(nodeName);
                }
                if (nodeObject != null) {
                    Computer Comp = nodeObject.toComputer();
                    try {
                        if ( Comp != null) {
                            if ( DiskSpaceMonitor.DESCRIPTOR.get(Comp)== null ){
                                log.println("No Slave Data available trying to get data from slave");
                                Thread.sleep(1000);
                                if ( DiskSpaceMonitor.DESCRIPTOR.get(Comp)== null )
                                    log.println(" Could not get Slave Information , Exiting Disk check for this slave");
                                return diskFreeSize;
                            }
                            diskFreeSize= Float.parseFloat(DiskSpaceMonitor.DESCRIPTOR.get(Comp).getGbLeft());
                        }
                    }
                    catch(NullPointerException e ){
                        log.println("Could not get Slave disk size Information , Exiting Disk check for this slave");
                        return diskFreeSize;
                    }
                    log.println("Total Disk Space Available is: " + diskFreeSize + "Gb");
                    if (nodeName == "") {
                        nodeName = "master";
                    }
                    log.println(" Node Name: " + nodeName);
                } else {
                    log.println("Node with name '" + nodeName + "' not found.");
                }
            } else {
                log.println("Jenkins not found.");
            }
            return diskFreeSize; // Return the value
        }
    }

    @Extension
	public static final class DescriptorImpl extends StepDescriptor {

        @Override
        public String getFunctionName() {
            return "diskcheck";
        }

		/**
		 * This human readable name is used in the configuration screen.
		 */
        @Override
		public String getDisplayName() {
			return "Enable Disk Check";
		}

        @Override
        public Set<? extends Class<?>> getRequiredContext() {
            return ImmutableSet
                .of(Launcher.class, FilePath.class, Run.class, TaskListener.class, EnvVars.class);
        }

	}
}
