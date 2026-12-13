//! Shell execution shared by the native Android backend and tests.
use serde::{Deserialize, Serialize};
use std::io::Read;
use std::process::{Command, Stdio};
use std::thread;
use std::time::{Duration, Instant};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Output {
    pub code: i32,
    pub stdout: String,
    pub timed_out: bool,
    pub truncated: bool,
}

#[cfg(unix)]
use std::os::unix::process::CommandExt;

pub fn run_script(script: &str, timeout: Duration) -> Result<Output, String> {
    let mut command = Command::new("su");
    command.args(["-c", script]).stdout(Stdio::piped()).stderr(Stdio::piped());
    #[cfg(unix)]
    unsafe {
        command.pre_exec(|| {
            if libc::setsid() < 0 { return Err(std::io::Error::last_os_error()); }
            Ok(())
        });
    }
    let mut child = command.spawn().map_err(|e| format!("cannot start su: {e}"))?;
    #[cfg(unix)]
    let pid = child.id() as i32;
    let stdout = child.stdout.take().ok_or("missing stdout")?;
    let stderr = child.stderr.take().ok_or("missing stderr")?;
    let out = thread::spawn(move || read_capped(stdout));
    let err = thread::spawn(move || read_capped(stderr));
    let start = Instant::now();
    let mut timed_out = false;
    let status = loop {
        if let Some(status) = child.try_wait().map_err(|e| e.to_string())? { break status; }
        if start.elapsed() >= timeout {
            timed_out = true;
            #[cfg(unix)]
            unsafe { libc::kill(-pid, libc::SIGKILL); }
            let _ = child.kill();
            let _ = child.wait();
            break child.wait().map_err(|e| e.to_string())?;
        }
        thread::sleep(Duration::from_millis(20));
    };
    let out_result = join_within(out, Duration::from_secs(2));
    let err_result = join_within(err, Duration::from_secs(2));
    let mut streams = Vec::new();
    let mut truncated = timed_out;
    for result in [out_result, err_result] {
        match result {
            JoinResult::Ready(text, cut) => { streams.push(text); truncated |= cut; }
            JoinResult::Pending => truncated = true,
        }
    }
    Ok(Output { code: status.code().unwrap_or(-1), stdout: streams.concat(), timed_out, truncated })
}

fn read_capped<R: Read>(mut stream: R) -> (String, bool) {
    let mut bytes = Vec::new();
    let mut buffer = [0u8; 8192];
    let mut truncated = false;
    loop {
        match stream.read(&mut buffer) {
            Ok(0) => break,
            Ok(n) => {
                let room = 64 * 1024 - bytes.len();
                if n <= room { bytes.extend_from_slice(&buffer[..n]); }
                else { bytes.extend_from_slice(&buffer[..room]); truncated = true; break; }
            }
            Err(e) if e.kind() == std::io::ErrorKind::Interrupted => continue,
            Err(_) => { truncated = true; break; }
        }
    }
    (String::from_utf8_lossy(&bytes).into_owned(), truncated)
}

enum JoinResult { Ready(String, bool), Pending }

fn join_within(handle: thread::JoinHandle<(String, bool)>, timeout: Duration) -> JoinResult {
    let start = Instant::now();
    loop {
        if handle.is_finished() {
            return match handle.join() {
                Ok((text, cut)) => JoinResult::Ready(text, cut),
                Err(_) => JoinResult::Ready("output reader panicked".into(), true),
            };
        }
        if start.elapsed() >= timeout { return JoinResult::Pending; }
        thread::sleep(Duration::from_millis(10));
    }
}
