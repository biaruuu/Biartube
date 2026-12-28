//! Parsers for the text that Android shell tools print.
use jni::objects::{JClass, JString};
use jni::sys::{jfloat, jlongArray, jstring};
use jni::JNIEnv;

/// Returns [mem_total, mem_available, swap_total, swap_free] in kB.
pub fn meminfo(text: &str) -> [i64; 4] {
    let mut out = [0i64; 4];
    for line in text.lines() {
        let mut parts = line.split_whitespace();
        let idx = match parts.next() {
            Some("MemTotal:") => 0,
            Some("MemAvailable:") => 1,
            Some("SwapTotal:") => 2,
            Some("SwapFree:") => 3,
            _ => continue,
        };
        out[idx] = parts.next().and_then(|v| v.parse().ok()).unwrap_or(0);
    }
    out
}

fn cpu_totals(stat: &str) -> Option<(u64, u64)> {
    let line = stat.lines().find(|l| l.starts_with("cpu "))?;
    // user nice system idle iowait irq softirq steal (guest is already in user)
    let v: Vec<u64> = line
        .split_whitespace()
        .skip(1)
        .take(8)
        .filter_map(|x| x.parse().ok())
        .collect();
    if v.len() < 5 {
        return None;
    }
    Some((v.iter().sum(), v[3] + v[4]))
}

/// Busy percentage between two /proc/stat samples, or -1 if unreadable.
pub fn cpu_load(before: &str, after: &str) -> f32 {
    match (cpu_totals(before), cpu_totals(after)) {
        (Some((t1, i1)), Some((t2, i2))) if t2 > t1 => {
            let total = (t2 - t1) as f32;
            let idle = i2.saturating_sub(i1) as f32;
            ((total - idle) / total * 100.0).clamp(0.0, 100.0)
        }
        _ => -1.0,
    }
}

/// Input: `top -b -n 1 -q -o PID,%CPU,RES,NAME`. Output: "pid\tcpu\tres\tname" lines.
pub fn processes(text: &str, limit: usize) -> String {
    let mut rows = Vec::new();
    for line in text.lines() {
        let p: Vec<&str> = line.split_whitespace().collect();
        if p.len() < 4 {
            continue;
        }
        let (Ok(pid), Ok(cpu)) = (p[0].parse::<u32>(), p[1].parse::<f32>()) else {
            continue;
        };
        let name = p[3];
        if name == "top" {
            continue;
        }
        rows.push(format!("{pid}\t{cpu:.1}\t{}\t{name}", p[2]));
        if rows.len() == limit {
            break;
        }
    }
    rows.join("\n")
}

fn text(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s).map(Into::into).unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_com_biaruuu_biartube_Native_meminfo<'a>(
    mut env: JNIEnv<'a>,
    _: JClass<'a>,
    input: JString<'a>,
) -> jlongArray {
    let values = meminfo(&text(&mut env, &input));
    match env.new_long_array(4) {
        Ok(array) => {
            let _ = env.set_long_array_region(&array, 0, &values);
            array.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_biaruuu_biartube_Native_cpuLoad<'a>(
    mut env: JNIEnv<'a>,
    _: JClass<'a>,
    before: JString<'a>,
    after: JString<'a>,
) -> jfloat {
    let a = text(&mut env, &before);
    let b = text(&mut env, &after);
    cpu_load(&a, &b)
}

#[no_mangle]
pub extern "system" fn Java_com_biaruuu_biartube_Native_processes<'a>(
    mut env: JNIEnv<'a>,
    _: JClass<'a>,
    input: JString<'a>,
) -> jstring {
    let rows = processes(&text(&mut env, &input), 12);
    env.new_string(rows)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_meminfo() {
        let m = meminfo("MemTotal: 3794000 kB\nMemFree: 1 kB\nMemAvailable: 1050000 kB\nSwapTotal: 3794000 kB\nSwapFree: 2500000 kB\n");
        assert_eq!(m, [3794000, 1050000, 3794000, 2500000]);
    }

    #[test]
    fn computes_cpu_load() {
        let a = "cpu  100 0 100 800 0 0 0 0 0 0\n";
        let b = "cpu  150 0 150 900 0 0 0 0 0 0\n";
        assert!((cpu_load(a, b) - 50.0).abs() < 0.01);
        assert_eq!(cpu_load("junk", b), -1.0);
    }

    #[test]
    fn parses_top() {
        let out = processes(" 12 9.3 188M com.android.systemui\n 13 1.0 4M top\nbad line\n", 5);
        assert_eq!(out, "12\t9.3\t188M\tcom.android.systemui");
    }
}
