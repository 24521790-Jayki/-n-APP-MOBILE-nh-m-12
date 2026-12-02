with open(r'C:/Users/DTC/StudioProjects/-n-APP-MOBILE-nh-m-12/app/src/main/res/layout/activity_profile.xml', 'r', encoding='utf-8') as f:
    lines = f.readlines()

new_lines = []
count = 0
for line in lines:
    if 'tvTodayReadingTime' in line:
        count += 1
        if count == 2:
            line = line.replace('tvTodayReadingTime', 'tvTodayReadingTimeBottom')
            print(f'Replaced line: {line.strip()}')
    new_lines.append(line)

with open(r'C:/Users/DTC/StudioProjects/-n-APP-MOBILE-nh-m-12/app/src/main/res/layout/activity_profile.xml', 'w', encoding='utf-8') as f:
    f.writelines(new_lines)

print(f'Total tvTodayReadingTime occurrences: {count}')
print('Fixed: replaced 2nd tvTodayReadingTime with tvTodayReadingTimeBottom')