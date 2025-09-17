package org.jenkinsci.plugin;

import org.jenkinsci.plugins.workflow.steps.Step;
import org.jenkinsci.plugins.workflow.steps.StepContext;
import org.jenkinsci.plugins.workflow.steps.StepExecution;
import org.jenkinsci.plugins.workflow.steps.SynchronousNonBlockingStepExecution;
import jenkins.model.Jenkins;
import hudson.model.Item;
import hudson.util.RunList;
import hudson.model.Run;
import hudson.model.Job;
import hudson.model.TaskListener;
import org.jenkinsci.plugins.workflow.steps.StepDescriptor;
import java.io.IOException;
import java.io.PrintStream;
import java.util.Set;
import hudson.Extension;
import hudson.FilePath;
import hudson.Launcher;
import org.kohsuke.stapler.DataBoundConstructor;
import lombok.Getter;
import hudson.EnvVars;
import com.google.common.collect.ImmutableSet;
import hudson.model.AutoCompletionCandidates;
import org.kohsuke.stapler.QueryParameter;
import hudson.model.ItemVisitor;
import hudson.model.Queue;
import hudson.model.ItemGroup;
import org.kohsuke.stapler.AncestorInPath;

/**
 * Class to find which build can be deleted.
 * 
 * @author Manoj Thakkar
 * 
 */
public class FilterHistoryBuild extends Step {

    private final String jobName;
    private final int daysBefore;
    
    /**
     * Constructor taking a list of buildsteps to use.
     * 
     * @param jobName
     *            what job we want to operate
     * @param daysBefore
     *            filter the builds before how many days
     */
    @DataBoundConstructor
    public FilterHistoryBuild(String jobName, int daysBefore) {
        this.jobName = jobName;
        this.daysBefore = daysBefore;
    }
    public String getJobName() {
        return jobName;
    }
    
    public int getDaysBefore() {
        return daysBefore;
    }
    
    @Override
    public StepExecution start(StepContext context) throws Exception {
        return new Execution(this, context);
    }
    
    private static class Execution extends SynchronousNonBlockingStepExecution<RunList<Run>> {
        @Getter
        private transient final FilterHistoryBuild step;
        
        @Getter
        private final transient TaskListener listener;

        Execution(FilterHistoryBuild step, StepContext context) throws IOException, InterruptedException {
            super(context);
            this.step = step;
            this.listener = context.get(TaskListener.class);
        }

        @Override
        protected RunList<Run> run() throws Exception {
            PrintStream log = getListener().getLogger();
            String jobName = getStep().getJobName();
            int daysBefore = getStep().getDaysBefore();
            int timeToDays = 24*60*60*1000;
            
            Jenkins jenkinsObject = Jenkins.getInstanceOrNull();
            if (jenkinsObject != null) {
                for (Item item : jenkinsObject.allItems()) {
                    if (item instanceof Job) {
                        Job job = (Job)item;
                        if (job.getName().equals(jobName)) {
                            return job.getBuilds().byTimestamp(0 , System.currentTimeMillis() - daysBefore*timeToDays);
                        }
                    }
                }
            } else {
                log.println("Jenkins not found.");
            }
            return null; // Return the value
        }
    }
    @Extension
	public static final class DescriptorImpl extends StepDescriptor {

        @Override
        public String getFunctionName() {
            return "filterHistoryBuild";
        }

		/**
		 * This human readable name is used in the configuration screen.
		 */
        @Override
		public String getDisplayName() {
			return "Filter History Build";
		}

        @Override
        public Set<? extends Class<?>> getRequiredContext() {
            return ImmutableSet
                .of(Launcher.class, FilePath.class, Run.class, TaskListener.class, EnvVars.class);
        }

        public AutoCompletionCandidates doAutoCompleteJobName(@AncestorInPath ItemGroup<?> container, @QueryParameter String value) {
            // TODO remove code copy&pasted from AutoCompletionCandidates.ofJobNames when it supports testing outside Item bound
            final AutoCompletionCandidates candidates = new AutoCompletionCandidates();
            class Visitor extends ItemVisitor {
                String prefix;

                Visitor(String prefix) {
                    this.prefix = prefix;
                }

                @Override
                public void onItem(Item i) {
                    String n = contextualNameOf(i);
                    if ((n.startsWith(value) || value.startsWith(n))
                            // 'foobar' is a valid candidate if the current value is 'foo'.
                            // Also, we need to visit 'foo' if the current value is 'foo/bar'
                            && (value.length() > n.length() || !n.substring(value.length()).contains("/"))
                            // but 'foobar/zot' isn't if the current value is 'foo'
                            // we'll first show 'foobar' and then wait for the user to type '/' to show the rest
                            && i.hasPermission(Item.READ)
                        // and read permission required
                            ) {
                        if (i instanceof Queue.Task && n.startsWith(value))
                            candidates.add(n);

                        // recurse
                        String oldPrefix = prefix;
                        prefix = n;
                        super.onItem(i);
                        prefix = oldPrefix;
                    }
                }

                private String contextualNameOf(Item i) {
                    if (prefix.endsWith("/") || prefix.length() == 0)
                        return prefix + i.getName();
                    else
                        return prefix + '/' + i.getName();
                }
            }

            if (container == null || container == Jenkins.getInstanceOrNull()) {
                new Visitor("").onItemGroup(Jenkins.getInstanceOrNull());
            } else {
                new Visitor("").onItemGroup(container);
                if (value.startsWith("/"))
                    new Visitor("/").onItemGroup(Jenkins.getInstanceOrNull());

                for (StringBuilder p = new StringBuilder("../"); value.startsWith(p.toString()); p .append("../")) {
                    container = ((Item) container).getParent();
                    new Visitor(p.toString()).onItemGroup(container);
                }
            }
            return candidates;
            // END of copy&paste
        }

	}
}