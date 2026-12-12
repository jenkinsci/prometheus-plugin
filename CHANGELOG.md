# Changelog

## Unreleased

### Added

- Added the opt-in `default_jenkins_builds_stage_agent_wait_seconds` gauge. Enable **Collect Pipeline stage agent wait metrics** to see how long a running Pipeline has been waiting for an agent or executor.
- Waits are reported by job, build number, and stage. Top-level waits use `stage=""`. If multiple requests share those labels, the gauge reports the longest wait. The sample disappears on the next metrics collection after the request leaves the queue.

See [GitHub Releases](https://github.com/jenkinsci/prometheus-plugin/releases) for published versions.
