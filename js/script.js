(function () {

  // =========================================================
  // API URL
  //
  // ใช้ origin และ context path ของหน้าปัจจุบัน ไม่ผูกกับพอร์ต 8080
  // (ทำงานได้เมื่อเข้าผ่านพอร์ตอื่น หรือผ่าน proxy)
  // =========================================================

  const firstSegment = window.location.pathname.split('/')[1] || '';

  const CONTEXT_PATH =
    (firstSegment && firstSegment.indexOf('.') === -1)
      ? '/' + firstSegment
      : '';

  const API_BASE = window.location.origin + CONTEXT_PATH + '/api';

  const BACKEND_URL = API_BASE + '/create';

  const PREFIXES_URL = (type) =>
    API_BASE + '/prefixes?type=' + encodeURIComponent(type);

  const EXPIRE_INFO_URL = API_BASE + '/expire-info';

  const LOOKUP_URL = (phone) =>
    API_BASE + '/lookup?phone=' + encodeURIComponent(phone);

  const PORTAL_URL_DIRECT =
    'http://xx.xx.xx.xx/portal/user-authen.php';

  // ความยาวสูงสุดของช่องข้อความ (ตรงกับ varchar(255) ใน DB และการตรวจฝั่งเซิร์ฟเวอร์)
  const MAX_TEXT_LENGTH = 255;


  // =========================================================
  // DOM
  // =========================================================

  const form = document.getElementById('wifiForm');

  const phoneInput = document.getElementById('phone');
  const phoneError = document.getElementById('phoneError');

  const prefixSelect = document.getElementById('prefix');

  const firstNameInput = document.getElementById('firstName');
  const lastNameInput = document.getElementById('lastName');

  const agreeCheckbox = document.getElementById('agreeTerms');
  const marketingCheckbox = document.getElementById('marketingConsent');

  const submitBtn = document.getElementById('submitBtn');
  const submitLabel = document.getElementById('submitLabel');

  const checkBtn = document.getElementById('check');
  const checkLabelDefault = checkBtn
    ? checkBtn.textContent.trim()
    : '';

  const roomFieldWrap = document.getElementById('roomFieldWrap');
  const vnFieldWrap = document.getElementById('vnFieldWrap');
  const visitorFieldWrap = document.getElementById('visitorFieldWrap');

  const roomInput = document.getElementById('roomNumber');
  const vnInput = document.getElementById('vnNumber');
  const visitorInput = document.getElementById('visitorNumber');

  const passportFieldWrap = document.getElementById('passportFieldWrap');
  const passportInput = document.getElementById('passport');
  const countrySelect = document.getElementById('countrySelect');

  const ipdExpireLabel = document.getElementById('ipdExpireLabel');
  const opdExpireLabel = document.getElementById('opdExpireLabel');
  const visitorExpireLabel = document.getElementById('visitorExpireLabel');
  const outExpireDate = document.getElementById('outExpireDate');

  const expireDaysByType = {
    IPD: null,
    OPD: null,
    visitor: null
  };

  const successCard = document.getElementById('successCard');

  const toast = document.getElementById('toast');
  const toastMessage = document.getElementById('toastMessage');

  let toastTimer = null;

  // กำลังส่งข้อมูล (กันกดซ้ำ)
  let submitting = false;

  // โหลดคำนำหน้าไม่สำเร็จ (แตะที่ช่องเพื่อลองใหม่)
  let prefixLoadFailed = false;

  [
    firstNameInput,
    lastNameInput,
    passportInput,
    countrySelect,
    roomInput,
    vnInput,
    visitorInput
  ].forEach((el) => {
    if (el) el.maxLength = MAX_TEXT_LENGTH;
  });


  // =========================================================
  // ภาษา: ถ้าเลือก International Visitor ให้แจ้งเตือนเป็นภาษาอังกฤษ
  // =========================================================

  function isForeign() {

    const nationality = document.querySelector(
      'input[name="nationality"]:checked'
    );

    return !!nationality && nationality.value === 'foreign';
  }

  function t(th, en) {
    return isForeign() ? en : th;
  }


  // =========================================================
  // PHONE VALIDATION
  // =========================================================

  /**
   * ตรวจว่าเป็นเบอร์ปลอมหรือไม่
   */
  function isFakePhone(phone) {

    // ต้องเป็นตัวเลข 7-15 หลัก
    if (!/^\d{7,15}$/.test(phone)) {
      return true;
    }

    // เลขซ้ำทั้งหมด เช่น 0000000000, 1111111111
    if (/^(\d)\1+$/.test(phone)) {
      return true;
    }

    // เลขเรียงขึ้น
    if (
      phone === "0123456789" ||
      phone === "1234567890"
    ) {
      return true;
    }

    // เลขเรียงลง
    if (
      phone === "9876543210" ||
      phone === "0987654321"
    ) {
      return true;
    }

    // รูปแบบซ้ำ เช่น 1212121212, 0101010101
    if (/^(\d{2})\1+$/.test(phone)) {
      return true;
    }

    return false;
  }


  /**
   * ตรวจสอบเบอร์โทรศัพท์
   * - ตัวเลข 10 หลัก ขึ้นต้นด้วย 06, 08 หรือ 09
   * - ไม่เป็นเบอร์ปลอม
   */
  function isValidPhone(phone) {

    phone = String(phone || '').trim();

    const prefixValid = /^(06|08|09)\d{8}$/.test(phone);

    if (!prefixValid) {
      return false;
    }

    if (isFakePhone(phone)) {
      return false;
    }

    return true;
  }


  // =========================================================
  // PHONE INPUT
  // =========================================================

  phoneInput.addEventListener('input', () => {

    // รับเฉพาะตัวเลข และไม่เกิน 10 หลัก
    phoneInput.value = phoneInput.value
      .replace(/\D/g, '')
      .slice(0, 10);

    const phone = phoneInput.value;

    const isEmpty = phone.length === 0;
    const isValid = isValidPhone(phone);

    if (!isEmpty && !isValid) {

      phoneError.textContent =
        t(
          'กรุณากรอกเบอร์โทรศัพท์ 10 หลักให้ถูกต้อง',
          'Please enter a valid 10-digit phone number'
        );

      phoneError.classList.remove('hidden');
      phoneInput.classList.add('border-red-400');

    } else {

      phoneError.classList.add('hidden');
      phoneInput.classList.remove('border-red-400');
    }

    updateCheckBtnState();
    updateSubmitState();
  });


  // =========================================================
  // แจ้งเตือนเมื่อกรอก/เลือกไม่ครบ
  //
  // กดปุ่มได้เสมอ ถ้าข้อมูลไม่ครบจะมี popup บอกว่าต้องกรอกหรือเลือกอะไร
  // พร้อมไฮไลต์ช่องนั้น เลื่อนหน้าไปที่ช่อง และโฟกัสให้
  // =========================================================

  function clearInvalid() {

    document.querySelectorAll('.is-invalid').forEach((el) => {
      el.classList.remove('is-invalid');
    });
  }

  function markInvalid(err) {

    clearInvalid();

    if (err.mark) {
      err.mark.classList.add('is-invalid');

      if (err.mark.scrollIntoView) {
        err.mark.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
    }

    showToast(err.message);

    if (err.el && err.el.focus) {
      try {
        err.el.focus({ preventScroll: true });
      } catch (e) {
        err.el.focus();
      }
    }
  }

  function radioGroup(name) {

    const first = document.querySelector('input[name="' + name + '"]');

    return first ? first.closest('.radio-row') : null;
  }

  function isBlank(value) {
    return String(value || '').trim().length === 0;
  }

  /**
   * ตรวจฟอร์มตามลำดับที่ปรากฏบนหน้า
   * คืน {el, mark, message} ของช่องแรกที่ยังไม่ถูกต้อง หรือ null ถ้าครบ
   */
  function validateForm() {

    const nationality = document.querySelector(
      'input[name="nationality"]:checked'
    );

    if (!nationality) {
      return {
        el: document.getElementById('natThai'),
        mark: radioGroup('nationality'),
        message: 'กรุณาเลือกสัญชาติ / Please select your nationality'
      };
    }

    if (nationality.value === 'foreign') {

      if (isBlank(countrySelect.value)) {
        return {
          el: countrySelect,
          mark: countrySelect,
          message: t('กรุณากรอกประเทศ', 'Please enter your country')
        };
      }

      if (isBlank(passportInput.value)) {
        return {
          el: passportInput,
          mark: passportInput,
          message: t(
            'กรุณากรอกเลข Passport',
            'Please enter your passport number'
          )
        };
      }
    }

    const phone = phoneInput.value.trim();

    if (isBlank(phone)) {

      phoneError.textContent = t(
        'กรุณากรอกเบอร์โทรศัพท์',
        'Please enter your phone number'
      );
      phoneError.classList.remove('hidden');

      return {
        el: phoneInput,
        mark: phoneInput,
        message: t(
          'กรุณากรอกเบอร์โทรศัพท์',
          'Please enter your phone number'
        )
      };
    }

    if (!isValidPhone(phone)) {

      phoneError.textContent = t(
        'กรุณากรอกเบอร์โทรศัพท์ 10 หลักให้ถูกต้อง',
        'Please enter a valid 10-digit phone number'
      );
      phoneError.classList.remove('hidden');

      return {
        el: phoneInput,
        mark: phoneInput,
        message: t(
          'เบอร์โทรศัพท์ไม่ถูกต้อง กรุณากรอก 10 หลัก ขึ้นต้นด้วย 06, 08 หรือ 09',
          'Invalid phone number. Please enter 10 digits starting with 06, 08 or 09'
        )
      };
    }

    if (prefixLoadFailed) {
      return {
        el: prefixSelect,
        mark: prefixSelect,
        message: t(
          'โหลดคำนำหน้าไม่สำเร็จ กรุณาแตะที่ช่องคำนำหน้าเพื่อลองใหม่',
          'Titles failed to load. Tap the title field to try again'
        )
      };
    }

    if (prefixSelect.disabled || isBlank(prefixSelect.value)) {
      return {
        el: prefixSelect,
        mark: prefixSelect,
        message: t('กรุณาเลือกคำนำหน้า', 'Please select your title')
      };
    }

    if (isBlank(firstNameInput.value)) {
      return {
        el: firstNameInput,
        mark: firstNameInput,
        message: t('กรุณากรอกชื่อ', 'Please enter your first name')
      };
    }

    if (isBlank(lastNameInput.value)) {
      return {
        el: lastNameInput,
        mark: lastNameInput,
        message: t('กรุณากรอกนามสกุล', 'Please enter your last name')
      };
    }

    const patientType = document.querySelector(
      'input[name="patientType"]:checked'
    );

    if (!patientType) {
      return {
        el: document.getElementById('patientOPD'),
        mark: radioGroup('patientType'),
        message: t(
          'กรุณาเลือกประเภทผู้ป่วย (OPD / IPD / Visitor)',
          'Please select a patient type (OPD / IPD / Visitor)'
        )
      };
    }

    if (patientType.value === 'IPD' && isBlank(roomInput.value)) {
      return {
        el: roomInput,
        mark: roomInput,
        message: t('กรุณากรอกเลขห้อง', 'Please enter your room number')
      };
    }

    if (patientType.value === 'visitor' && isBlank(visitorInput.value)) {
      return {
        el: visitorInput,
        mark: visitorInput,
        message: t(
          'กรุณากรอกหมายเหตุ (Visitor)',
          'Please enter the visitor comment'
        )
      };
    }

    if (!agreeCheckbox.checked) {
      return {
        el: agreeCheckbox,
        mark: agreeCheckbox.closest('.agree-row'),
        message: t(
          'กรุณากดยอมรับนโยบายความเป็นส่วนตัว',
          'Please accept the Privacy Policy'
        )
      };
    }

    return null;
  }

  // เอาไฮไลต์ออกเมื่อผู้ใช้เริ่มแก้ช่องนั้น
  function onFieldEdited(e) {

    const target = e.target;

    if (!target || !target.classList) return;

    target.classList.remove('is-invalid');

    const group = target.closest
      ? target.closest('.radio-row, .agree-row')
      : null;

    if (group) {
      group.classList.remove('is-invalid');
    }
  }

  form.addEventListener('input', onFieldEdited);
  form.addEventListener('change', onFieldEdited);


  // =========================================================
  // CHECK BUTTON (ค้นหาผู้ที่เคยลงทะเบียน)
  // =========================================================

  function updateCheckBtnState() {

    if (!checkBtn) return;

    // กดได้เสมอ ถ้าเบอร์ไม่ถูกต้องจะมีข้อความแจ้งตอนกด
    checkBtn.disabled = submitting;
  }


  // =========================================================
  // FETCH PREFIXES
  // =========================================================

  function currentNationality() {

    const nationality = document.querySelector(
      'input[name="nationality"]:checked'
    );

    return nationality ? nationality.value : 'thai';
  }

  async function fetchPrefixes(type) {

    prefixLoadFailed = false;

    prefixSelect.disabled = true;

    prefixSelect.innerHTML =
      '<option value="" disabled selected>กำลังโหลด...</option>';

    try {

      const res = await fetch(PREFIXES_URL(type));

      const data = await res.json();

      if (!res.ok || !data || !data.ok) {
        throw new Error('prefixes failed');
      }

      prefixSelect.innerHTML =
        '<option value="" disabled selected>' +
        t('เลือก', 'Select') +
        '</option>';

      (data.prefixes || []).forEach((name) => {

        const opt = document.createElement('option');

        opt.value = name;
        opt.textContent = name;

        prefixSelect.appendChild(opt);
      });

      prefixSelect.disabled = false;

    } catch (error) {

      console.log(error);

      prefixLoadFailed = true;

      checkStatus();

      // เปิดช่องไว้ เพื่อให้แตะแล้วลองโหลดใหม่ได้
      prefixSelect.disabled = false;

      prefixSelect.innerHTML =
        '<option value="" disabled selected>โหลดไม่สำเร็จ แตะเพื่อลองใหม่</option>';
    }

    updateSubmitState();
  }

  prefixSelect.addEventListener('focus', () => {

    if (prefixLoadFailed) {
      fetchPrefixes(currentNationality());
    }
  });


  // =========================================================
  // FETCH EXPIRE INFO
  // =========================================================

  async function fetchExpireInfo() {

    try {

      const res = await fetch(EXPIRE_INFO_URL);

      const data = await res.json();

      if (data && data.ok) {

        if (
          typeof data.expireIpd !== 'undefined' &&
          data.expireIpd !== null
        ) {

          expireDaysByType.IPD = Number(data.expireIpd);

          if (ipdExpireLabel) {
            ipdExpireLabel.textContent =
              `expired ${data.expireIpd} day`;
          }
        }


        if (
          typeof data.expireOpd !== 'undefined' &&
          data.expireOpd !== null
        ) {

          expireDaysByType.OPD = Number(data.expireOpd);

          if (opdExpireLabel) {
            opdExpireLabel.textContent =
              `expired ${data.expireOpd} day`;
          }
        }


        if (
          typeof data.expireVisitor !== 'undefined' &&
          data.expireVisitor !== null
        ) {

          expireDaysByType.visitor =
            Number(data.expireVisitor);

          if (visitorExpireLabel) {
            visitorExpireLabel.textContent =
              `expired ${data.expireVisitor} day`;
          }
        }
      }

    } catch (error) {

      console.log(error);

      // ถ้าโหลดไม่ได้ ให้ใช้ข้อความเดิมจาก HTML
    }
  }


  // =========================================================
  // CHECK EXISTING REGISTRATION
  // =========================================================

  async function checkExistingRegistration() {

    if (!checkBtn || submitting) return;

    const phone = phoneInput.value.trim();

    if (!isValidPhone(phone)) {

      markInvalid({
        el: phoneInput,
        mark: phoneInput,
        message: isBlank(phone)
          ? t('กรุณากรอกเบอร์โทรศัพท์', 'Please enter your phone number')
          : t(
            'เบอร์โทรศัพท์ไม่ถูกต้อง กรุณากรอก 10 หลัก ขึ้นต้นด้วย 06, 08 หรือ 09',
            'Invalid phone number. Please enter 10 digits starting with 06, 08 or 09'
          )
      });

      return;
    }


    checkBtn.disabled = true;
    checkBtn.textContent = 'กำลังค้นหา...';


    try {

      const res = await fetch(LOOKUP_URL(phone));

      let data = null;

      try {
        data = await res.json();
      } catch (e) {
        data = null;
      }


      if (data && data.ok && data.found) {

        const expireDateText =
          data.expireDate
            ? formatBackendDate(data.expireDate)
            : null;

        showSuccess(
          data.username,
          data.password,
          PORTAL_URL_DIRECT,
          expireDateText
        );

      } else if (data && data.ok && !data.found) {

        showToast(
          t(
            'ไม่พบข้อมูลการลงทะเบียนของเบอร์นี้ที่ยังไม่หมดอายุ',
            'No active registration found for this phone number'
          )
        );

      } else {

        showToast(
          (data && data.message) ||
          t(
            'ค้นหาไม่สำเร็จ กรุณาลองใหม่อีกครั้ง',
            'Search failed. Please try again'
          )
        );
      }

    } catch (error) {

      console.log(error);

      showToast(
        t(
          'ค้นหาไม่สำเร็จ กรุณาลองใหม่อีกครั้ง',
          'Search failed. Please try again'
        )
      );

    } finally {

      updateCheckBtnState();

      checkBtn.textContent =
        checkLabelDefault;
    }
  }


  if (checkBtn) {
    checkBtn.addEventListener(
      'click',
      checkExistingRegistration
    );
  }


  // =========================================================
  // NATIONALITY
  // =========================================================

  const nationalityRadios =
    document.querySelectorAll(
      'input[name="nationality"]'
    );


  nationalityRadios.forEach((radio) => {

    radio.addEventListener('change', () => {

      prefixSelect.value = '';


      if (
        radio.value === 'thai' &&
        radio.checked
      ) {

        passportFieldWrap.classList.remove('open');

        fetchPrefixes('thai');

      } else if (
        radio.value === 'foreign' &&
        radio.checked
      ) {

        passportFieldWrap.classList.add('open');

        fetchPrefixes('foreign');
      }


      updateCheckBtnState();
      updateSubmitState();
    });
  });


  // =========================================================
  // PATIENT TYPE
  // =========================================================

  const patientRadios =
    document.querySelectorAll(
      'input[name="patientType"]'
    );


  patientRadios.forEach((radio) => {

    radio.addEventListener('change', () => {


      // IPD
      if (
        radio.value === 'IPD' &&
        radio.checked
      ) {

        roomFieldWrap.classList.add('open');

        vnFieldWrap.classList.remove('open');

        visitorFieldWrap.classList.remove('open');


        roomInput.setAttribute(
          'required',
          'required'
        );

        vnInput.removeAttribute('required');

        vnInput.value = '';

        visitorInput.value = '';
      }


      // OPD
      else if (
        radio.value === 'OPD' &&
        radio.checked
      ) {

        vnFieldWrap.classList.add('open');

        roomFieldWrap.classList.remove('open');

        visitorFieldWrap.classList.remove('open');


        // VN ไม่บังคับ
        vnInput.removeAttribute('required');

        roomInput.removeAttribute('required');

        roomInput.value = '';

        visitorInput.value = '';
      }


      // VISITOR
      else if (
        radio.value === 'visitor' &&
        radio.checked
      ) {

        visitorFieldWrap.classList.add('open');

        roomFieldWrap.classList.remove('open');

        vnFieldWrap.classList.remove('open');


        roomInput.removeAttribute('required');

        vnInput.removeAttribute('required');

        visitorInput.setAttribute('required', 'required');

        roomInput.value = '';

        vnInput.value = '';
      }


      updateSubmitState();
    });
  });


  // =========================================================
  // SUBMIT BUTTON STATE
  //
  // ปุ่มกดได้เสมอ (ยกเว้นขณะกำลังส่งข้อมูล) การตรวจความครบถ้วนทำตอนกดปุ่ม
  // =========================================================

  function updateSubmitState() {

    submitBtn.disabled = submitting;
  }


  // =========================================================
  // TOAST
  // =========================================================

  function showToast(message) {

    toastMessage.textContent =
      message;

    toast.classList.add('show');

    clearTimeout(toastTimer);

    toastTimer = setTimeout(() => {

      toast.classList.remove('show');

    }, 4000);
  }


  // =========================================================
  // LOADING
  // =========================================================

  function setLoading(isLoading) {

    submitting = isLoading;

    submitBtn.disabled =
      isLoading;


    if (isLoading) {

      submitLabel.innerHTML = '';

      const spinner =
        document.createElement('span');

      spinner.className =
        'spinner';

      submitLabel.appendChild(
        spinner
      );


      Array.from(form.elements)
        .forEach((el) => {

          if (el !== submitBtn) {
            el.disabled = true;
          }
        });

    } else {

      submitLabel.textContent =
        'ลงทะเบียน';


      Array.from(form.elements)
        .forEach((el) => {

          el.disabled = false;
        });


      updateCheckBtnState();

      updateSubmitState();
    }
  }


  // =========================================================
  // DATE
  // =========================================================

  function formatDateDMY(date) {

    const d =
      String(date.getDate())
        .padStart(2, '0');

    const m =
      String(date.getMonth() + 1)
        .padStart(2, '0');

    const y =
      date.getFullYear();


    return `${d}/${m}/${y}`;
  }


  function formatBackendDate(value) {

    // รูปแบบ YYYY-MM-DD จากเซิร์ฟเวอร์: แปลงตรง ๆ ไม่ผ่าน Date
    // เพื่อไม่ให้วันที่เลื่อนตาม timezone
    const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(value));

    if (iso) {
      return `${iso[3]}/${iso[2]}/${iso[1]}`;
    }

    const d =
      new Date(value);


    if (isNaN(d.getTime())) {
      return value;
    }


    return formatDateDMY(d);
  }


  // =========================================================
  // EXPIRE FALLBACK
  // =========================================================

  function computeExpireDateFallback(
    patientType
  ) {

    const days =
      expireDaysByType[patientType];


    if (
      days === null ||
      typeof days === 'undefined' ||
      isNaN(days)
    ) {

      return null;
    }


    const d =
      new Date();


    d.setDate(
      d.getDate() + days
    );


    return formatDateDMY(d);
  }


  // =========================================================
  // PORTAL LOGIN
  // =========================================================

  function autoSubmitPortalLogin(
    username,
    password,
    portalUrl
  ) {

    if (!username || !password || !portalUrl) {
      alert('ข้อมูลสำหรับเชื่อมต่อ WiFi ไม่ครบ');
      return;
    }

    const connectBtn =
      document.getElementById('connectBtn');

    if (connectBtn) {
      connectBtn.disabled = true;
      connectBtn.textContent = 'กำลังเชื่อมต่อ...';
    }


    const loginForm =
      document.createElement('form');


    loginForm.action =
      portalUrl;

    loginForm.method =
      'POST';

    // ใช้หน้าปัจจุบัน
    loginForm.target =
      '_self';

    loginForm.style.display =
      'none';

    loginForm.acceptCharset =
      'UTF-8';


    const userField =
      document.createElement('input');

    userField.type =
      'hidden';

    userField.name =
      'txtLogin';

    userField.value =
      username;


    const passField =
      document.createElement('input');

    passField.type =
      'hidden';

    passField.name =
      'txtPasswd';

    passField.value =
      password;


    loginForm.appendChild(
      userField
    );

    loginForm.appendChild(
      passField
    );


    document.body.appendChild(
      loginForm
    );


    loginForm.submit();
  }

  // =========================================================
  // SUCCESS
  // =========================================================

  function showSuccess(
    username,
    password,
    portalUrl,
    expireDateText
  ) {

    document.getElementById(
      'outUsername'
    ).textContent =
      username;


    document.getElementById(
      'outPassword'
    ).textContent =
      password;


    if (outExpireDate) {

      outExpireDate.textContent =
        expireDateText || '-';
    }


    form.classList.add(
      'hidden'
    );

    successCard.classList.remove(
      'hidden'
    );


    const connectBtn =
      document.getElementById(
        'connectBtn'
      );


    connectBtn.onclick = () => {

      autoSubmitPortalLogin(
        username,
        password,
        portalUrl
      );
    };
  }


  // =========================================================
  // CREATE ACCOUNT
  // =========================================================

  async function createAccount(
    formData
  ) {

    try {

      const response =
        await fetch(
          BACKEND_URL,
          {
            method: 'POST',

            headers: {
              'Content-Type':
                'application/json'
            },

            body:
              JSON.stringify(
                formData
              ),
          }
        );


      let data = null;

      try {
        data = await response.json();
      } catch (e) {
        data = null;
      }


      if (
        response.ok &&
        data &&
        data.ok
      ) {

        // ใช้วันหมดอายุจาก backend
        // ถ้าไม่มี ให้คำนวณ fallback

        const expireDateText =
          data.expireDate
            ? formatBackendDate(
              data.expireDate
            )
            : computeExpireDateFallback(
              formData.patientType
            );


        showSuccess(
          data.username,
          data.password,
          PORTAL_URL_DIRECT,
          expireDateText
        );


      } else {

        // ล้มเหลวที่ฝั่งเซิร์ฟเวอร์ (เช่น DB หลุด) ให้อัปเดตแถบแจ้งเตือนทันที
        checkStatus();

        showToast(
          (data && data.message) ||
          t(
            'ขอรับ WiFi ไม่สำเร็จ กรุณาลองใหม่อีกครั้ง',
            'Unable to get WiFi. Please try again'
          )
        );
      }


    } catch (error) {

      console.log(error);

      checkStatus();

      showToast(
        t(
          'ขอรับ WiFi ไม่สำเร็จ กรุณาลองใหม่อีกครั้ง',
          'Unable to get WiFi. Please try again'
        )
      );


    } finally {

      setLoading(false);
    }
  }


  // =========================================================
  // FORM SUBMIT
  // =========================================================

  form.addEventListener(
    'submit',
    (e) => {

      e.preventDefault();


      // กันกดซ้ำขณะกำลังส่ง
      if (submitting) {
        return;
      }


      // ระบบ/ฐานข้อมูลใช้งานไม่ได้: ไม่ส่งฟอร์ม ตรวจสถานะใหม่อีกครั้งแล้วบอกผู้ใช้
      if (serviceDown) {

        checkStatus().then(() => {

          showToast(
            serviceDown
              ? serviceDownTitle()
              : t(
                'ระบบกลับมาใช้งานได้แล้ว กรุณากดลงทะเบียนอีกครั้ง',
                'The system is back. Please press Register again'
              )
          );
        });

        return;
      }


      // ตรวจความครบถ้วน ถ้าไม่ครบจะแจ้งว่าต้องกรอก/เลือกอะไร
      const problem = validateForm();

      if (problem) {

        markInvalid(problem);

        return;
      }


      clearInvalid();


      const patientType =
        document.querySelector(
          'input[name="patientType"]:checked'
        ).value;


      const nationality =
        document.querySelector(
          'input[name="nationality"]:checked'
        ).value;


      // อ่านค่าก่อน setLoading (setLoading ปิดช่องกรอกชั่วคราว)
      const formData = {

        phone:
          phoneInput.value.trim(),

        prefix:
          prefixSelect.value,

        firstName:
          firstNameInput.value.trim(),

        lastName:
          lastNameInput.value.trim(),

        nationality,

        passport:
          nationality === 'foreign'
            ? passportInput.value.trim()
            : '',

        country:
          nationality === 'foreign'
            ? countrySelect.value.trim()
            : '',

        patientType,

        roomNumber:
          patientType === 'IPD'
            ? roomInput.value.trim()
            : '',

        vnNumber:
          patientType === 'OPD'
            ? vnInput.value.trim()
            : '',

        visitorNumber:
          patientType === 'visitor'
            ? visitorInput.value.trim()
            : '',

        agreeTerms:
          agreeCheckbox.checked,

        marketingConsent:
          marketingCheckbox.checked,
      };


      setLoading(true);


      createAccount(
        formData
      );
    }
  );


  // =========================================================
  // BACK BUTTON
  // =========================================================

  document.getElementById('backBtn').addEventListener('click', () => {

    const username =
      document.getElementById('outUsername').textContent.trim();

    const password =
      document.getElementById('outPassword').textContent.trim();

    if (
      !username ||
      !password ||
      username === '-' ||
      password === '-'
    ) {
      showToast('ไม่พบ Username / Password');
      return;
    }

    // ส่ง Username + Password ไปหน้า Portal (ไม่มีการ submit login)
    const portalUrl =
      PORTAL_URL_DIRECT +
      '?username=' +
      encodeURIComponent(username) +
      '&password=' +
      encodeURIComponent(password);

    window.location.href = portalUrl;
  });


  // =========================================================
  // SERVICE STATUS (ฐานข้อมูล/เซิร์ฟเวอร์ใช้งานไม่ได้)
  //
  // ถามเซิร์ฟเวอร์เป็นระยะ ถ้า DB หลุดหรือเซิร์ฟเวอร์ไม่ตอบ จะแสดงแถบแจ้งเตือน
  // บนหน้าและไม่ส่งฟอร์ม เมื่อกลับมาใช้ได้จะซ่อนแถบเองและโหลดข้อมูลที่ขาดซ้ำ
  // =========================================================

  const STATUS_URL = API_BASE + '/status';

  const STATUS_POLL_MS = 20000;

  const serviceBanner =
    document.getElementById('serviceBanner');

  const serviceBannerTitle =
    document.getElementById('serviceBannerTitle');

  const serviceBannerText =
    document.getElementById('serviceBannerText');

  let serviceDown = false;

  // 'db' = เซิร์ฟเวอร์ตอบว่า DB ใช้ไม่ได้ / 'network' = ติดต่อเซิร์ฟเวอร์ไม่ได้
  let serviceDownReason = 'db';


  function serviceDownTitle() {

    return serviceDownReason === 'network'
      ? t(
        'เชื่อมต่อระบบไม่ได้',
        'Cannot reach the server'
      )
      : t(
        'ระบบฐานข้อมูลขัดข้อง ขณะนี้ลงทะเบียนไม่ได้',
        'Database unavailable. Registration is not possible right now'
      );
  }


  function serviceDownText() {

    return serviceDownReason === 'network'
      ? t(
        'ตรวจสอบการเชื่อมต่อเครือข่ายแล้วลองใหม่ หรือติดต่อเจ้าหน้าที่',
        'Please check your network connection and try again, or contact staff'
      )
      : t(
        'กรุณาลองใหม่ภายหลัง หรือติดต่อเจ้าหน้าที่',
        'Please try again later or contact staff'
      );
  }


  function renderServiceBanner() {

    if (!serviceBanner) return;

    if (serviceDown) {

      serviceBannerTitle.textContent = serviceDownTitle();

      serviceBannerText.textContent = serviceDownText();

      serviceBanner.classList.remove('hidden');

    } else {

      serviceBanner.classList.add('hidden');
    }
  }


  function setServiceState(down, reason) {

    const changed =
      down !== serviceDown ||
      (down && reason !== serviceDownReason);

    serviceDown = down;

    if (down && reason) {
      serviceDownReason = reason;
    }

    // แสดงซ้ำทุกครั้งที่ถามสถานะ เพื่อให้ข้อความตรงกับภาษาที่เลือกอยู่
    renderServiceBanner();

    if (changed && !down) {

      // กลับมาใช้ได้แล้ว: โหลดข้อมูลที่อาจโหลดไม่สำเร็จตอนที่ระบบหลุด
      if (prefixLoadFailed) {
        fetchPrefixes(currentNationality());
      }

      fetchExpireInfo();
    }
  }


  async function checkStatus() {

    try {

      const res = await fetch(
        STATUS_URL,
        { cache: 'no-store' }
      );

      // เซิร์ฟเวอร์รุ่นเก่ายังไม่มี /status: ไม่ถือว่าระบบหลุด
      if (res.status === 404) {
        return;
      }

      let data = null;

      try {
        data = await res.json();
      } catch (e) {
        data = null;
      }

      if (res.ok && data && data.ok) {
        setServiceState(false);
      } else {
        setServiceState(true, 'db');
      }

    } catch (error) {

      console.log(error);

      setServiceState(true, 'network');
    }
  }


  document.addEventListener('visibilitychange', () => {

    if (!document.hidden) {
      checkStatus();
    }
  });


  // =========================================================
  // INITIAL LOAD
  // =========================================================

  // ตรวจสถานะระบบทันที และถามซ้ำเป็นระยะ
  checkStatus();

  setInterval(checkStatus, STATUS_POLL_MS);

  // โหลด default state สำหรับสัญชาติไทย
  fetchPrefixes('thai');

  // โหลดวันหมดอายุ
  fetchExpireInfo();

  updateCheckBtnState();

  updateSubmitState();


})();
