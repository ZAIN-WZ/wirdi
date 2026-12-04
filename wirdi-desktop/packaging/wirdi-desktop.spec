Name:           wirdi-desktop
Version:        1.7
Release:        1
Summary:        رفيق وردي لسطح المكتب — مزامنة محلية مع الهاتف وأداة في لوحة KDE

License:        MIT
BuildArch:      noarch
Source0:        %{name}-%{version}.tar.gz

Requires:       python3 >= 3.10
Requires:       plasma-workspace
Requires:       kf6-kirigami
Requires:       qt6-qtdeclarative
Requires:       kf6-kpackage
Requires:       kf6-kconfig
Requires:       kf6-kservice
Requires:       qt6-qttools
Requires:       libnotify

%description
خدمة خفيفة تعمل في الخلفية وأداة في لوحة KDE Plasma. تعرض أوراد اليوم
والسلسلة في شريط صغير، وتُنجز الأوراد من الكمبيوتر، وتزامن الهاتف فورًا
عبر شبكة Wi-Fi المحلية. لا حساب ولا سحابة ولا إنترنت.

%prep
%autosetup -n %{name}-%{version}

%build

%install
install -Dpm0644 wirdi_daemon.py %{buildroot}%{_libexecdir}/wirdi-desktop/wirdi_daemon.py
install -Dpm0644 wirdi_ctl.py %{buildroot}%{_libexecdir}/wirdi-desktop/wirdi_ctl.py
install -Dpm0644 reorder_panel.py %{buildroot}%{_libexecdir}/wirdi-desktop/reorder_panel.py

install -Dpm0755 packaging/wirdi-ctl %{buildroot}%{_bindir}/wirdi-ctl
install -Dpm0755 packaging/wirdi-daemon %{buildroot}%{_bindir}/wirdi-daemon
install -Dpm0755 packaging/wirdi-pair %{buildroot}%{_bindir}/wirdi-pair
install -Dpm0755 packaging/wirdi-setup %{buildroot}%{_bindir}/wirdi-setup

sed -i 's|@LIBEXECDIR@|%{_libexecdir}|g' \
    %{buildroot}%{_bindir}/wirdi-ctl \
    %{buildroot}%{_bindir}/wirdi-daemon \
    %{buildroot}%{_bindir}/wirdi-pair \
    %{buildroot}%{_bindir}/wirdi-setup

mkdir -p %{buildroot}%{_datadir}/plasma/plasmoids
cp -a plasmoid %{buildroot}%{_datadir}/plasma/plasmoids/com.wirdi.daily

install -Dpm0644 packaging/wirdi.desktop %{buildroot}%{_datadir}/applications/wirdi.desktop
install -Dpm0644 packaging/wirdi-daemon.desktop %{buildroot}%{_sysconfdir}/xdg/autostart/wirdi-daemon.desktop

%post
if [ -x /usr/bin/update-desktop-database ]; then
    /usr/bin/update-desktop-database -q || :
fi

%postun
if [ -x /usr/bin/update-desktop-database ]; then
    /usr/bin/update-desktop-database -q || :
fi

%files
%license LICENSE
%doc README.md
%{_libexecdir}/wirdi-desktop/
%{_bindir}/wirdi-ctl
%{_bindir}/wirdi-daemon
%{_bindir}/wirdi-pair
%{_bindir}/wirdi-setup
%{_datadir}/plasma/plasmoids/com.wirdi.daily/
%{_datadir}/applications/wirdi.desktop
%config(noreplace) %{_sysconfdir}/xdg/autostart/wirdi-daemon.desktop

%changelog
* Wed Dec 02 2026 Wirdi contributors - 1.7-1
- أول حزمة RPM: خدمة سطح المكتب، أداة التحكّم، بلازميد وردي، وتشغيل تلقائي.
- أداة «اتممت» في الشريط مع عدد الأوراد الكامل عند إكمال اليوم.
- إعادة اتصال تلقائية بعد الإقلاع أو تغيّر عنوان الهاتف.
