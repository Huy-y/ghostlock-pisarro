//! Asynchronous JNI bridge so WebView remains responsive during su prompts.
use ghostlock_core::shell::{run_script, Output};
use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::jstring;
use serde_json::{json, Value};
use std::collections::HashMap;
use std::sync::{Arc, Mutex};
use std::time::Duration;

struct Job { result: Option<Output> }
static JOBS: std::sync::LazyLock<Mutex<HashMap<String, Arc<Mutex<Job>>>>> =
    std::sync::LazyLock::new(|| Mutex::new(HashMap::new()));

fn jobs() -> std::sync::MutexGuard<'static, HashMap<String, Arc<Mutex<Job>>>> {
    JOBS.lock().unwrap()
}

fn encode(env: &mut JNIEnv, value: Value) -> jstring {
    env.new_string(value.to_string()).map(|v| v.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_ghostlock_app_MainActivity_nativeStart(
    mut env: JNIEnv, _class: JClass, script: JString,
) -> jstring {
    let script: String = env.get_string(&script).map(|s| s.into()).unwrap_or_default();
    let id = format!("{}", std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH).unwrap_or_default().as_nanos());
    let slot = Arc::new(Mutex::new(Job { result: None }));
    jobs().insert(id.clone(), slot.clone());
    std::thread::spawn(move || {
        let result = if script.trim().is_empty() {
            Output { code: -1, stdout: "empty command".into(), timed_out: false, truncated: false }
        } else {
            run_script(&script, Duration::from_secs(30)).unwrap_or_else(|message| Output {
                code: -1, stdout: message, timed_out: false, truncated: false,
            })
        };
        slot.lock().unwrap().result = Some(result);
    });
    encode(&mut env, json!({"id": id, "done": false, "code": 0, "stdout": "", "timed_out": false, "truncated": false}))
}

#[no_mangle]
pub extern "system" fn Java_com_ghostlock_app_MainActivity_nativePoll(
    mut env: JNIEnv, _class: JClass, id: JString,
) -> jstring {
    let id: String = env.get_string(&id).map(|s| s.into()).unwrap_or_default();
    let slot = jobs().get(&id).cloned();
    let reply = match slot {
        Some(job) => match job.lock().unwrap().result.clone() {
            Some(result) => {
                let value = json!({"id": id, "done": true, "code": result.code,
                    "stdout": result.stdout, "timed_out": result.timed_out, "truncated": result.truncated});
                jobs().remove(&id);
                value
            }
            None => json!({"id": id, "done": false, "code": 0, "stdout": "", "timed_out": false, "truncated": false}),
        },
        None => json!({"id": id, "done": true, "code": -1, "stdout": "unknown job", "timed_out": false, "truncated": false}),
    };
    encode(&mut env, reply)
}
