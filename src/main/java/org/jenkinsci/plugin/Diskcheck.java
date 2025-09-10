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

import hudson.tasks.Builder;
import jenkins.tasks.SimpleBuildStep;
import hudson.model.TaskListener;
import hudson.tasks.BuildStepDescriptor;
import hudson.model.AbstractProject;
import hudson.model.Run;
import org.jenkinsci.Symbol;

/**
 * Class to allow any build step to be performed before the SCM checkout occurs.
 * 
 * @author Manoj Thakkar
 * 
 */


public class Diskcheck extends Builder implements SimpleBuildStep {


	private final boolean failOnError;

	/**
	 * Constructor taking a list of buildsteps to use.
	 * 
	 * @param buildstep
	 *            list of but steps configured in the UI
	 */
	@DataBoundConstructor
	public Diskcheck(boolean failOnError) {
		this.failOnError = failOnError;
	}
    
    public boolean getFailOnError() {
        return failOnError;
    }

	/**
	 * Overridden perform step, this is where we do all the work.
	 * 
	 * Checks to make sure we have some buildsteps set, and then calls the
	 * prebuild and perform on all of them.
	 * 
	 * @todo handle build steps failure in some sort of reasonable way
	 * 
	 * @param build
	 * @param workspace
	 * @param launcher
	 * @param listener
	 */
    @Override
    public void perform(Run build,
                        FilePath workspace,
                        Launcher launcher,
                        TaskListener listener) throws InterruptedException, IOException {
		PrintStream log = listener.getLogger();
		// Default value of disk space check is 1Gb		
		int SpaceThreshold;
		SpaceThreshold = PluginImpl.getInstance().getSpacecheck();

        FilePath workspaceDir = new FilePath(build.getRootDir());

		log.println("Disk space threshold is set to :" + SpaceThreshold + "Gb");
		log.println("Checking disk space Now at :" + workspaceDir.toString());

        {
            /* touch workspace so that it is created on first time */
            if (!workspaceDir.exists()) {
                workspaceDir.mkdirs();
            }
            Node node1 = build.getExecutor().getOwner().getNode();
    
            Computer Comp = node1.toComputer();
    
            String NodeName = node1.getNodeName();
    
            int roundedSize=0;
            try 
            {
                if ( Comp != null) {
    
                    String baseName = workspaceDir.getBaseName();
                    String buildWorkSpace = workspaceDir.toString();
                    String buildScript = String.format("new File(\"%s\").getFreeSpace()",buildWorkSpace);
    
                    String diskSpace = RemotingDiagnostics.executeGroovy(buildScript, Comp.getChannel());
                    try { 
                        diskSpace = diskSpace.split(":")[diskSpace.split(" ").length-1].replaceAll("\\s+","");
                    }
                    catch (Exception e){
                        diskSpace = null;
                    }
                    // If we can not get the disk space from remote diagnostic we shall use the diskcheck as a backup
                    if ( diskSpace == null) {
                        log.println("diskspace is "+ diskSpace);
                        if ( DiskSpaceMonitor.DESCRIPTOR.get(Comp)== null )
                        {   log.println("No Slave Data available trying to get data from slave");
                        Thread.sleep(1000);
                        if ( DiskSpaceMonitor.DESCRIPTOR.get(Comp)== null )
    
                            log.println(" Could not get Slave Information , Exiting Disk check for this slave");
                        return;
                        }
                        AbstractDiskSpaceMonitor.getAll();
                        long size = DiskSpaceMonitor.DESCRIPTOR.get(Comp).size;
                        DiskSpaceMonitorDescriptor.DiskSpace diskSpaceMonitor = new DiskSpaceMonitorDescriptor.DiskSpace(baseName, size);
                        roundedSize= (int)Float.parseFloat(diskSpaceMonitor.getGbLeft());
                    } else {
                        log.println ( "Total Disk space in workspace is "+ diskSpace);
    
                        roundedSize = (int) (Long.parseLong(diskSpace) / (1024 * 1024 * 1024));
                        //roundedSize = (int) (size / (1024 * 1024 * 1024));
                    }
                }
            }
            catch(NullPointerException e ){
                log.println("Could not get Slave disk size Information , Exiting Disk check for this slave");
                return;
            }
            log.println("Total Disk Space Available is: " + roundedSize + "Gb");
    
            if (NodeName == "") {
                NodeName = "master";
            }
    
            log.println(" Node Name: " + NodeName);
    
            log.println("Running Prebuild steps");
            if (roundedSize < SpaceThreshold
                    && !(PluginImpl.getInstance().isDiskrecyclerenabled())) {
                throw new AbortException(
                        "Disk Space is too low please look into it before starting a build");
                        
            }
		}
    }

    @Extension @Symbol("diskcheck")
	public static final class DescriptorImpl extends BuildStepDescriptor<Builder> {

		/**
		 * This human readable name is used in the configuration screen.
		 */
        @Override
		public String getDisplayName() {
			return "Enable Disk Check";
		}

        @Override
        public boolean isApplicable(Class<? extends AbstractProject> t) {
            return true;
        }

	}
}
