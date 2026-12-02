import re

with open(r'C:/Users/DTC/StudioProjects/-n-APP-MOBILE-nh-m-12/app/src/main/res/layout/activity_profile.xml', 'r', encoding='utf-8') as f:
    content = f.read()

start_marker = '<!-- 3. Khối Thống kê Chuỗi 7 ngày đọc liên tục (Streak Card) -->'
end_marker = '<!-- 4. Danh sách tính năng (Menu Action List Card) -->'

start_idx = content.find(start_marker)
end_idx = content.find(end_marker)

if start_idx == -1 or end_idx == -1:
    print('ERROR: Markers not found')
    exit(1)

new_section = '''        <!-- 3. Khối Thời gian đọc hôm nay (Reading Time Card) -->
        <com.google.android.material.card.MaterialCardView
            android:id="@+id/cardReadingTime"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:clickable="true"
            android:focusable="true"
            android:foreground="?attr/selectableItemBackground"
            app:cardBackgroundColor="#FFFFFF"
            app:cardCornerRadius="16dp"
            app:cardElevation="0dp"
            app:strokeColor="#E2E8F0"
            app:strokeWidth="1dp">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="14dp">

                <!-- Hàng 1 -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="center_vertical"
                    android:orientation="horizontal">

                    <ImageView
                        android:layout_width="20dp"
                        android:layout_height="20dp"
                        android:contentDescription="Clock"
                        android:src="@drawable/ic_clock" />

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_marginStart="6dp"
                        android:layout_weight="1"
                        android:text="Thời gian đọc hôm nay"
                        android:textColor="#111827"
                        android:textSize="15sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <!-- Hàng 2 -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="4dp"
                    android:gravity="center_vertical"
                    android:orientation="horizontal">

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="Mỗi phút đọc đều được ghi lại."
                        android:textColor="#6B7280"
                        android:textSize="12sp" />

                    <TextView
                        android:id="@+id/tvTodayReadingTime"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="0 phút"
                        android:textColor="#2563EB"
                        android:textSize="13sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <!-- Thời gian đọc hôm nay (clickable area) -->
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="12dp"
                    android:background="@drawable/bg_home_indicator"
                    android:backgroundTint="#F8FAFC"
                    android:gravity="center_vertical"
                    android:orientation="horizontal"
                    android:padding="10dp">

                    <ImageView
                        android:layout_width="16dp"
                        android:layout_height="16dp"
                        android:contentDescription="Clock"
                        android:src="@drawable/ic_clock" />

                    <TextView
                        android:id="@+id/tvTodayReadingTimeBottom"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_marginStart="6dp"
                        android:layout_weight="1"
                        android:text="0 phút"
                        android:textColor="#111827"
                        android:textSize="13sp"
                        android:textStyle="bold" />

                    <ImageView
                        android:layout_width="18dp"
                        android:layout_height="18dp"
                        android:contentDescription="Arrow"
                        android:src="@drawable/ic_chevron_right"
                        app:tint="#9CA3AF" />
                </LinearLayout>
            </LinearLayout>
        </com.google.android.material.card.MaterialCardView>

        <!-- 4. Danh sách tính năng (Menu Action List Card) -->'''

content = content[:start_idx] + new_section + content[end_idx:]

with open(r'C:/Users/DTC/StudioProjects/-n-APP-MOBILE-nh-m-12/app/src/main/res/layout/activity_profile.xml', 'w', encoding='utf-8') as f:
    f.write(content)

print('SUCCESS: ProfileActivity XML updated')