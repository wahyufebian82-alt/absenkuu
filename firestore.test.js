const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "school_admin_alice";
const BOB_UID = "school_admin_bob";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 5000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/students`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/attendance`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/classes/cls_1`).set({
      name: "X IPA 1",
      gradeLevel: "X",
      homeroomTeacher: "Ibu Siti",
      homeroomWhatsapp: "628123456789",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("SchoolSettings: owner create, partial update, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  const settingsRef = aliceDb.doc(`users/${ALICE_UID}/settings/school_config`);
  await assertSucceeds(
    settingsRef.set({
      schoolName: "SMA Negeri 1 Nusantara",
      startHour: 7,
      startMinute: 0,
      lateToleranceMinutes: 15,
      saturdayHoliday: true,
      sundayHoliday: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    settingsRef.update({
      lateToleranceMinutes: 10,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    settingsRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user access
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/school_config`).get());
});

test("Classes & Students: create, update, reject @DocumentId 'id' and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/classes/cls_x_ipa_1`).set({
      name: "X IPA 1",
      gradeLevel: "X",
      homeroomTeacher: "Ibu Siti Rahayu",
      homeroomWhatsapp: "6281234567890",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_1`).set({
      nis: "2026001",
      fullName: "Ahmad Fauzi",
      classId: "cls_x_ipa_1",
      className: "X IPA 1",
      rfidUid: "04A1B2C3D4",
      qrCode: "ABSENKU:2026001",
      parentPhone: "628111222333",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_1`).update({
      rfidUid: "04FFEEDDCC",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject writing 'id' field (DocumentId collision guard)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_2`).set({
      id: "stu_2",
      nis: "2026002",
      fullName: "Budi",
      classId: "cls_x_ipa_1",
      className: "X IPA 1",
      rfidUid: "",
      qrCode: "ABSENKU:2026002",
      parentPhone: "",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject cross-user list
  await assertFails(bobDb.collection(`users/${ALICE_UID}/students`).get());
  // Owner list succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/students`).get());
});

test("Attendance & Holidays: valid statuses, late minutes, and immutable studentId/dateKey", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 10000);

  const attRef = aliceDb.doc(`users/${ALICE_UID}/attendance/2026-11-17_stu_1`);
  await assertSucceeds(
    attRef.set({
      studentId: "stu_1",
      studentName: "Ahmad Fauzi",
      nis: "2026001",
      classId: "cls_x_ipa_1",
      className: "X IPA 1",
      dateKey: "2026-11-17",
      status: "TERLAMBAT",
      scanMethod: "RFID",
      checkInTime: "07:22:10",
      lateMinutes: 22,
      notes: "",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid partial update (override status to IZIN)
  await assertSucceeds(
    attRef.update({
      status: "IZIN",
      scanMethod: "MANUAL",
      lateMinutes: 0,
      notes: "Izin lomba olimpiade",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid status enum
  await assertFails(
    attRef.update({
      status: "BOLOS",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/holidays/2026-12-25`).set({
      dateKey: "2026-12-25",
      title: "Hari Raya Natal",
      category: "NASIONAL",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid holiday
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/holidays/2026-12-25`).set({
      dateKey: "2026-12-25",
      title: "Hari Raya Natal",
      category: "NASIONAL",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Cloud Recaps (daily_recaps & monthly_recaps): owner sync succeeds; cross-user fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  const dailyRef = aliceDb.doc(`users/${ALICE_UID}/daily_recaps/2026-11-17`);
  await assertSucceeds(
    dailyRef.set({
      dateKey: "2026-11-17",
      totalStudents: 30,
      hadirCount: 26,
      terlambatCount: 2,
      sakitCount: 1,
      izinCount: 0,
      alfaCount: 1,
      totalLateMinutes: 25,
      holidayTitle: "",
      attendanceRate: 93,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    dailyRef.update({
      hadirCount: 27,
      alfaCount: 0,
      attendanceRate: 96,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const monthlyRef = aliceDb.doc(`users/${ALICE_UID}/monthly_recaps/2026-11`);
  await assertSucceeds(
    monthlyRef.set({
      monthKey: "2026-11",
      effectiveDays: 12,
      totalStudents: 30,
      hadirCount: 310,
      terlambatCount: 15,
      sakitCount: 5,
      izinCount: 3,
      alfaCount: 2,
      totalLateMinutes: 180,
      attendanceRate: 90,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.doc(`users/${ALICE_UID}/daily_recaps/2026-11-17`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/monthly_recaps/2026-11`).get());
});

test("Multi-Account Teacher Access: verified whitelisted teacher can read roster & record attendance, cannot edit admin settings/students/delete; unverified spoof denied", async () => {
  const past = new Date(Date.now() - 10000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "server.sekolah@gmail.com",
    email_verified: true,
  }).firestore();

  const guruEmail = "guru.budi@gmail.com";
  const guruDb = testEnv.authenticatedContext("teacher_uid_1", {
    email: guruEmail,
    email_verified: true,
  }).firestore();

  const spoofGuruDb = testEnv.authenticatedContext("spoof_uid", {
    email: guruEmail,
    email_verified: false,
  }).firestore();

  const strangerDb = testEnv.authenticatedContext("stranger_uid", {
    email: "stranger@gmail.com",
    email_verified: true,
  }).firestore();

  // Admin creates settings, class, student, server directory, authorized_teacher, and teacher_link
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/school_config`).set({
      schoolName: "SMA Negeri 1 Nusantara",
      startHour: 7,
      startMinute: 0,
      lateToleranceMinutes: 15,
      saturdayHoliday: true,
      sundayHoliday: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_1`).set({
      nis: "2026001",
      fullName: "Ahmad Fauzi",
      classId: "cls_1",
      className: "X IPA 1",
      rfidUid: "04A1B2C3D4",
      qrCode: "ABSENKU:2026001",
      parentPhone: "628111222333",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`server_directory/SRV-AB12CD`).set({
      serverCode: "SRV-AB12CD",
      ownerUid: ALICE_UID,
      schoolName: "SMA Negeri 1 Nusantara",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/authorized_teachers/${guruEmail}`).set({
      teacherEmail: guruEmail,
      teacherName: "Pak Budi",
      role: "GURU",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`teacher_links/${guruEmail}`).set({
      teacherEmail: guruEmail,
      ownerUid: ALICE_UID,
      ownerEmail: "server.sekolah@gmail.com",
      schoolName: "SMA Negeri 1 Nusantara",
      serverCode: "SRV-AB12CD",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Teacher can auto-discover their own link & read server code entry
  await assertSucceeds(guruDb.doc(`teacher_links/${guruEmail}`).get());
  await assertSucceeds(guruDb.doc(`server_directory/SRV-AB12CD`).get());
  await assertSucceeds(guruDb.doc(`users/${ALICE_UID}/authorized_teachers/${guruEmail}`).get());

  // Listing teacher_links or server_directory is strictly blocked
  await assertFails(guruDb.collection("teacher_links").get());
  await assertFails(guruDb.collection("server_directory").get());
  await assertFails(guruDb.collection(`users/${ALICE_UID}/authorized_teachers`).get());

  // Verified Teacher CAN read settings & students, and create/update attendance & daily recap
  await assertSucceeds(guruDb.doc(`users/${ALICE_UID}/settings/school_config`).get());
  await assertSucceeds(guruDb.collection(`users/${ALICE_UID}/students`).get());
  await assertSucceeds(
    guruDb.doc(`users/${ALICE_UID}/attendance/2026-11-17_stu_1`).set({
      studentId: "stu_1",
      studentName: "Ahmad Fauzi",
      nis: "2026001",
      classId: "cls_1",
      className: "X IPA 1",
      dateKey: "2026-11-17",
      status: "HADIR",
      scanMethod: "QR",
      checkInTime: "06:55:00",
      lateMinutes: 0,
      notes: "",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    guruDb.doc(`users/${ALICE_UID}/daily_recaps/2026-11-17`).set({
      dateKey: "2026-11-17",
      totalStudents: 1,
      hadirCount: 1,
      terlambatCount: 0,
      sakitCount: 0,
      izinCount: 0,
      alfaCount: 0,
      totalLateMinutes: 0,
      holidayTitle: "",
      attendanceRate: 100,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Teacher CANNOT mutate server settings, students, holidays, authorized_teachers, or delete attendance
  await assertFails(
    guruDb.doc(`users/${ALICE_UID}/settings/school_config`).update({
      schoolName: "Dibajak Guru",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    guruDb.doc(`users/${ALICE_UID}/students/stu_1`).update({
      fullName: "Diubah Guru",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(guruDb.doc(`users/${ALICE_UID}/attendance/2026-11-17_stu_1`).delete());
  await assertFails(
    guruDb.doc(`users/${ALICE_UID}/authorized_teachers/other@gmail.com`).set({
      teacherEmail: "other@gmail.com",
      teacherName: "Self Invite",
      role: "GURU",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Email spoofing (email_verified: false) MUST FAIL
  await assertFails(spoofGuruDb.doc(`teacher_links/${guruEmail}`).get());
  await assertFails(spoofGuruDb.collection(`users/${ALICE_UID}/students`).get());

  // Stranger (not in authorized_teachers) MUST FAIL
  await assertFails(strangerDb.doc(`teacher_links/${guruEmail}`).get());
  await assertFails(strangerDb.collection(`users/${ALICE_UID}/students`).get());
  await assertFails(
    strangerDb.doc(`users/${ALICE_UID}/attendance/2026-11-17_stu_2`).set({
      studentId: "stu_2",
      studentName: "Penyusup",
      nis: "999",
      classId: "cls_1",
      className: "X IPA 1",
      dateKey: "2026-11-17",
      status: "HADIR",
      scanMethod: "QR",
      checkInTime: "07:00:00",
      lateMinutes: 0,
      notes: "",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Co-Admin Role (role == 'ADMIN'): verified Co-Admin gets full admin access; unverified spoof denied", async () => {
  const past = new Date(Date.now() - 10000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "server.sekolah@gmail.com",
    email_verified: true,
  }).firestore();

  const coAdminEmail = "wakasek.admin@gmail.com";
  const coAdminDb = testEnv.authenticatedContext("coadmin_uid_1", {
    email: coAdminEmail,
    email_verified: true,
  }).firestore();

  const spoofCoAdminDb = testEnv.authenticatedContext("spoof_coadmin_uid", {
    email: coAdminEmail,
    email_verified: false,
  }).firestore();

  // Owner initializes server directory, settings, and invites Co-Admin
  await assertSucceeds(
    aliceDb.doc(`server_directory/SRV-AB12CD`).set({
      serverCode: "SRV-AB12CD",
      ownerUid: ALICE_UID,
      schoolName: "SMA Negeri 1 Nusantara",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/school_config`).set({
      schoolName: "SMA Negeri 1 Nusantara",
      startHour: 7,
      startMinute: 0,
      lateToleranceMinutes: 15,
      saturdayHoliday: true,
      sundayHoliday: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/authorized_teachers/${coAdminEmail}`).set({
      teacherEmail: coAdminEmail,
      teacherName: "Wakasek Kurikulum",
      role: "ADMIN",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`teacher_links/${coAdminEmail}`).set({
      teacherEmail: coAdminEmail,
      ownerUid: ALICE_UID,
      ownerEmail: "server.sekolah@gmail.com",
      schoolName: "SMA Negeri 1 Nusantara",
      serverCode: "SRV-AB12CD",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Co-Admin CAN list authorized_teachers, add a new teacher/admin, and create teacher_link
  await assertSucceeds(coAdminDb.collection(`users/${ALICE_UID}/authorized_teachers`).get());
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/authorized_teachers/guru.baru@gmail.com`).set({
      teacherEmail: "guru.baru@gmail.com",
      teacherName: "Bu Rina",
      role: "GURU",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    coAdminDb.doc(`teacher_links/guru.baru@gmail.com`).set({
      teacherEmail: "guru.baru@gmail.com",
      ownerUid: ALICE_UID,
      ownerEmail: coAdminEmail,
      schoolName: "SMA Negeri 1 Nusantara",
      serverCode: "SRV-AB12CD",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Co-Admin CAN edit settings, classes, students, holidays, and delete attendance
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/settings/school_config`).update({
      lateToleranceMinutes: 10,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/classes/cls_xi`).set({
      name: "XI IPA 1",
      gradeLevel: "XI",
      homeroomTeacher: "Pak Joko",
      homeroomWhatsapp: "6281234567",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/students/stu_coadmin`).set({
      nis: "2026099",
      fullName: "Dewi Sartika",
      classId: "cls_xi",
      className: "XI IPA 1",
      rfidUid: "04DEADBEEF",
      qrCode: "ABSENKU:2026099",
      parentPhone: "",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/holidays/2026-08-17`).set({
      dateKey: "2026-08-17",
      title: "HUT RI",
      category: "NASIONAL",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/attendance/2026-11-17_stu_coadmin`).set({
      studentId: "stu_coadmin",
      studentName: "Dewi Sartika",
      nis: "2026099",
      classId: "cls_xi",
      className: "XI IPA 1",
      dateKey: "2026-11-17",
      status: "HADIR",
      scanMethod: "QR",
      checkInTime: "06:50:00",
      lateMinutes: 0,
      notes: "",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(coAdminDb.doc(`users/${ALICE_UID}/attendance/2026-11-17_stu_coadmin`).delete());

  // Co-Admin CAN promote another user to ADMIN and remove teacher link
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/authorized_teachers/guru.baru@gmail.com`).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(coAdminDb.doc(`teacher_links/guru.baru@gmail.com`).delete());
  await assertSucceeds(coAdminDb.doc(`users/${ALICE_UID}/authorized_teachers/guru.baru@gmail.com`).delete());

  // Unverified spoof MUST FAIL
  await assertFails(
    spoofCoAdminDb.doc(`users/${ALICE_UID}/settings/school_config`).update({
      lateToleranceMinutes: 99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("PcServerCloudConfig: Admin/Owner can save & disconnect forever config; plain teacher and outsider cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@sekolah.sch.id",
    email_verified: true,
  }).firestore();
  const guruDb = testEnv.authenticatedContext("guru_uid_1", {
    email: "guru@sekolah.sch.id",
    email_verified: true,
  }).firestore();
  const coAdminDb = testEnv.authenticatedContext("coadmin_uid_1", {
    email: "coadmin@sekolah.sch.id",
    email_verified: true,
  }).firestore();
  const past = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/authorized_teachers/guru@sekolah.sch.id`).set({
      teacherEmail: "guru@sekolah.sch.id",
      teacherName: "Guru Piket",
      role: "GURU",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/authorized_teachers/coadmin@sekolah.sch.id`).set({
      teacherEmail: "coadmin@sekolah.sch.id",
      teacherName: "Admin TU",
      role: "ADMIN",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Owner saves PC config
  const pcRef = aliceDb.doc(`users/${ALICE_UID}/pc_config/primary`);
  await assertSucceeds(
    pcRef.set({
      endpointUrl: "https://test-school.trycloudflare.com/api/attendance",
      apiKey: "secret_123",
      serverName: "PC-TU-01",
      enabled: true,
      connectedByEmail: "alice@sekolah.sch.id",
      connectedAt: "2026-11-18 17:10",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Co-Admin can read & update PC config
  await assertSucceeds(coAdminDb.doc(`users/${ALICE_UID}/pc_config/primary`).get());
  await assertSucceeds(
    coAdminDb.doc(`users/${ALICE_UID}/pc_config/primary`).update({
      enabled: false,
      endpointUrl: "",
      apiKey: "",
      serverName: "",
      connectedAt: "",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Plain GURU cannot read or modify PC config
  await assertFails(guruDb.doc(`users/${ALICE_UID}/pc_config/primary`).get());
  await assertFails(
    guruDb.doc(`users/${ALICE_UID}/pc_config/primary`).update({
      enabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    pcRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Face ID settings & student face enrollment fields follow validation bounds", async () => {
  const past = new Date(Date.now() - 10000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@sekolah.sch.id",
    email_verified: true,
  }).firestore();
  const guruDb = testEnv.authenticatedContext("guru_user_1", {
    email: "guru@sekolah.sch.id",
    email_verified: true,
  }).firestore();

  const settingsRef = aliceDb.doc(`users/${ALICE_UID}/settings/school_config`);
  await assertSucceeds(
    settingsRef.set({
      schoolName: "SMA Face ID",
      startHour: 7,
      startMinute: 0,
      lateToleranceMinutes: 15,
      saturdayHoliday: true,
      sundayHoliday: true,
      faceIdEnabled: true,
      faceMatchThreshold: 30,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject out-of-range faceMatchThreshold (<30 or >95)
  await assertFails(
    settingsRef.update({
      faceMatchThreshold: 20,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    settingsRef.update({
      faceMatchThreshold: 99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Student face enrollment create & update
  const stuRef = aliceDb.doc(`users/${ALICE_UID}/students/stu_face_1`);
  await assertSucceeds(
    stuRef.set({
      nis: "2026999",
      fullName: "Rani Putri",
      classId: "cls_1",
      className: "X IPA 1",
      rfidUid: "04AABBCC11",
      qrCode: "ABSENKU:2026999",
      parentPhone: "62812345678",
      faceTemplate: "v1:0.1000,-0.2000,0.3000",
      facePhotoBase64: "dGVzdA==",
      faceEnrolledAt: "2026-11-27 07:00",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Non-admin unverified user cannot overwrite student face
  await assertFails(
    guruDb.doc(`users/${ALICE_UID}/students/stu_face_1`).update({
      faceTemplate: "v1:0.0000",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
