use std::fs::File;
use std::io::Read;

use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jlong, JNI_FALSE, JNI_TRUE};
use jni::EnvUnowned;
use zip::ZipArchive;

fn is_safe_entry_name(name: &str) -> bool {
    if name.is_empty() || name.contains('\0') {
        return false;
    }

    let normalized = name.replace('\\', "/");
    if normalized.starts_with('/') {
        return false;
    }

    let bytes = normalized.as_bytes();
    if bytes.len() >= 2 && bytes[1] == b':' {
        return false;
    }

    !normalized.split('/').any(|part| part == "..")
}

fn validate_archive(path: &str, max_expanded_bytes: u64, max_entries: usize) -> bool {
    if max_expanded_bytes == 0 || max_entries == 0 {
        return false;
    }

    let file = match File::open(path) {
        Ok(file) => file,
        Err(_) => return false,
    };
    let mut archive = match ZipArchive::new(file) {
        Ok(archive) => archive,
        Err(_) => return false,
    };

    let entry_count = archive.len();
    if entry_count == 0 || entry_count > max_entries {
        return false;
    }

    if archive.validate_header_consistency().is_err() {
        return false;
    }

    let mut expanded_bytes = 0_u64;
    let mut buffer = [0_u8; 16 * 1024];

    for index in 0..entry_count {
        let mut entry = match archive.by_index(index) {
            Ok(entry) => entry,
            Err(_) => return false,
        };

        let entry_name = match entry.name() {
            Ok(name) => name,
            Err(_) => return false,
        };
        if !is_safe_entry_name(entry_name.as_ref()) {
            return false;
        }

        loop {
            let count = match entry.read(&mut buffer) {
                Ok(count) => count,
                Err(_) => return false,
            };
            if count == 0 {
                break;
            }
            expanded_bytes = match expanded_bytes.checked_add(count as u64) {
                Some(total) if total <= max_expanded_bytes => total,
                _ => return false,
            };
        }
    }

    true
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_iceclient_app_NativeCore_nativeValidateArchivePath<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    path: JString<'caller>,
    max_expanded_bytes: jlong,
    max_entries: jint,
) -> jboolean {
    let outcome = unowned_env.with_env(|_env| -> Result<jboolean, jni::errors::Error> {
        if max_expanded_bytes <= 0 || max_entries <= 0 {
            return Ok(JNI_FALSE);
        }
        let path_text = path.to_string();
        Ok(if validate_archive(&path_text, max_expanded_bytes as u64, max_entries as usize) {
            JNI_TRUE
        } else {
            JNI_FALSE
        })
    });

    outcome.resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

#[cfg(test)]
mod tests {
    use super::is_safe_entry_name;

    #[test]
    fn accepts_normal_archive_paths() {
        assert!(is_safe_entry_name("manifest.json"));
        assert!(is_safe_entry_name("textures/blocks/stone.png"));
        assert!(is_safe_entry_name("worlds/My World/level.dat"));
    }

    #[test]
    fn rejects_path_traversal_and_absolute_paths() {
        assert!(!is_safe_entry_name("../outside.txt"));
        assert!(!is_safe_entry_name("textures/../../outside.txt"));
        assert!(!is_safe_entry_name("/absolute/path"));
        assert!(!is_safe_entry_name("C:/outside.txt"));
        assert!(!is_safe_entry_name("bad\\..\\outside.txt"));
    }
}
